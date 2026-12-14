"""Build the price-fetch Lambda package and deploy the Daily Finance stack.

Works against real AWS or LocalStack. For LocalStack, set AWS_ENDPOINT_URL
(for example http://localhost:4566) and any test credentials; boto3 reads the
endpoint from the environment.

    python infrastructure/deploy.py --environment dev
"""

import argparse
import hashlib
import shutil
import subprocess
import sys
import tempfile
from pathlib import Path

import boto3
from botocore.exceptions import ClientError

ROOT = Path(__file__).resolve().parent.parent
LAMBDA_DIR = ROOT / "backend-python"
TEMPLATE = Path(__file__).resolve().parent / "cloudformation.yaml"
BUILD_DIR = Path(__file__).resolve().parent / "build"
PACKAGE_SOURCES = [LAMBDA_DIR / "lambda_handler.py", LAMBDA_DIR / "requirements.txt"]
PRUNED_DIRS = {"__pycache__", "tests"}


def package_hash():
    digest = hashlib.sha256()
    for source in PACKAGE_SOURCES:
        digest.update(source.read_bytes())
    return digest.hexdigest()[:12]


def build_package():
    zip_path = BUILD_DIR / f"price-fetch-{package_hash()}.zip"
    if zip_path.exists():
        print(f"Reusing {zip_path.name}")
        return zip_path

    BUILD_DIR.mkdir(exist_ok=True)
    with tempfile.TemporaryDirectory() as tmp:
        target = Path(tmp) / "package"
        print("Installing Lambda dependencies for linux x86_64, python 3.11")
        subprocess.run(
            [
                sys.executable, "-m", "pip", "install", "--quiet",
                "--platform", "manylinux2014_x86_64",
                "--implementation", "cp",
                "--python-version", "3.11",
                "--only-binary=:all:",
                "--target", str(target),
                "-r", str(LAMBDA_DIR / "requirements.txt"),
            ],
            check=True,
        )
        for directory in sorted(target.rglob("*"), reverse=True):
            if directory.is_dir() and directory.name in PRUNED_DIRS:
                shutil.rmtree(directory)
        shutil.copy(LAMBDA_DIR / "lambda_handler.py", target)
        shutil.make_archive(str(zip_path.with_suffix("")), "zip", target)

    print(f"Built {zip_path.name} ({zip_path.stat().st_size / 1_000_000:.1f} MB)")
    return zip_path


def ensure_bucket(s3, bucket, region):
    try:
        s3.head_bucket(Bucket=bucket)
    except ClientError:
        options = {} if region == "us-east-1" else {"CreateBucketConfiguration": {"LocationConstraint": region}}
        s3.create_bucket(Bucket=bucket, **options)
        s3.put_public_access_block(
            Bucket=bucket,
            PublicAccessBlockConfiguration={
                "BlockPublicAcls": True,
                "IgnorePublicAcls": True,
                "BlockPublicPolicy": True,
                "RestrictPublicBuckets": True,
            },
        )
        print(f"Created artifact bucket {bucket}")


def upload_package(s3, bucket, zip_path):
    key = f"lambda/{zip_path.name}"
    try:
        s3.head_object(Bucket=bucket, Key=key)
        print(f"Package already uploaded as s3://{bucket}/{key}")
    except ClientError:
        s3.upload_file(str(zip_path), bucket, key)
        print(f"Uploaded s3://{bucket}/{key}")
    return key


def stack_exists(cloudformation, name):
    try:
        stacks = cloudformation.describe_stacks(StackName=name)["Stacks"]
    except ClientError:
        return False
    return stacks[0]["StackStatus"] != "REVIEW_IN_PROGRESS"


def deploy_stack(cloudformation, name, parameters):
    arguments = {
        "StackName": name,
        "TemplateBody": TEMPLATE.read_text(encoding="utf-8"),
        "Parameters": [{"ParameterKey": key, "ParameterValue": value} for key, value in parameters.items()],
        "Capabilities": ["CAPABILITY_NAMED_IAM"],
    }
    if stack_exists(cloudformation, name):
        try:
            cloudformation.update_stack(**arguments)
        except ClientError as error:
            if "No updates are to be performed" in str(error):
                print(f"Stack {name} is already up to date")
                return
            raise
        waiter = cloudformation.get_waiter("stack_update_complete")
    else:
        cloudformation.create_stack(**arguments)
        waiter = cloudformation.get_waiter("stack_create_complete")
    print(f"Waiting for stack {name}")
    waiter.wait(StackName=name, WaiterConfig={"Delay": 5, "MaxAttempts": 120})


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--environment", default="dev", choices=["dev", "staging", "prod"])
    parser.add_argument("--alert-email", default="", help="email subscribed to pipeline alerts")
    args = parser.parse_args()

    session = boto3.session.Session()
    region = session.region_name or "us-east-1"
    account = session.client("sts", region_name=region).get_caller_identity()["Account"]
    s3 = session.client("s3", region_name=region)
    cloudformation = session.client("cloudformation", region_name=region)

    zip_path = build_package()
    bucket = f"daily-finance-artifacts-{account}-{args.environment}"
    ensure_bucket(s3, bucket, region)
    key = upload_package(s3, bucket, zip_path)

    stack = f"daily-finance-{args.environment}"
    deploy_stack(cloudformation, stack, {
        "Environment": args.environment,
        "CodeBucket": bucket,
        "CodeKey": key,
        "AlertEmail": args.alert_email,
    })

    outputs = cloudformation.describe_stacks(StackName=stack)["Stacks"][0].get("Outputs", [])
    for output in sorted(outputs, key=lambda item: item["OutputKey"]):
        print(f"{output['OutputKey']}: {output['OutputValue']}")


if __name__ == "__main__":
    main()
