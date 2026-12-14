UPDATE assets
SET purchase_price = (
        SELECT ROUND(SUM(d.quantity * d.purchase_price) / SUM(d.quantity), 4)
        FROM assets d
        WHERE d.user_id = assets.user_id AND d.symbol = assets.symbol AND d.type = assets.type),
    quantity = (
        SELECT SUM(d.quantity)
        FROM assets d
        WHERE d.user_id = assets.user_id AND d.symbol = assets.symbol AND d.type = assets.type)
WHERE id IN (
    SELECT MIN(id) FROM assets GROUP BY user_id, symbol, type HAVING COUNT(*) > 1);

DELETE FROM assets
WHERE id NOT IN (SELECT MIN(id) FROM assets GROUP BY user_id, symbol, type);

ALTER TABLE assets ADD CONSTRAINT uq_assets_user_symbol_type UNIQUE (user_id, symbol, type);
