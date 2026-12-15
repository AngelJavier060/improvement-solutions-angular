package com.improvementsolutions.dto.inventory;

import java.math.BigDecimal;

/** Una variante con el saldo real de bodega (current_qty) y su producto. */
public class InventoryStockRowDto {
    public Long productId;
    public String productCode;
    public String productName;
    public String category;
    public String productImage;
    public Long variantId;
    public String variantCode;
    public String sizeLabel;
    public BigDecimal currentQty;
    public BigDecimal minQty;
    public String location;
    public String brand;
}
