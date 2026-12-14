export function errorMessage(error, fallback) {
  const problem = error.response?.data;
  if (problem?.errors) {
    return Object.entries(problem.errors)
      .map(([field, message]) => `${field} ${message}`)
      .join(', ');
  }
  return problem?.detail ?? fallback;
}
