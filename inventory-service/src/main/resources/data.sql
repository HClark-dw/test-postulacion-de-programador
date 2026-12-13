INSERT INTO inventory_items (sku, name, available_quantity, unit_price)
VALUES
    ('SKU-LAPTOP-01', 'Laptop Pro 16', 15, 1250.00),
    ('SKU-MOUSE-02', 'Wireless Ergonomic Mouse', 50, 45.00),
    ('SKU-KEYBOARD-03', 'Mechanical Keyboard RGB', 30, 110.00),
    ('SKU-MONITOR-04', '27-inch 4K Monitor', 5, 420.00),
    ('SKU-OUT-OF-STOCK', 'Limited Edition Dock', 0, 199.99)
ON CONFLICT (sku) DO NOTHING;
