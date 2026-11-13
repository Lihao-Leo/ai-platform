package ps.lylb.ai.guide.integration.fact;

import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * 商品事实（R4 回源快照）
 */
@Data
public class ProductFact implements Serializable {

    private static final long serialVersionUID = 1L;

    /** SKU ID */
    private String skuId;

    /** 商品标题 */
    private String title;

    /** 品牌 */
    private String brand;

    /** 品类 */
    private String category;

    /** 销售状态: ON_SALE/OFF_SALE */
    private String saleStatus;

    /** 可售门店范围（CSV；"*"=全部门店） */
    private String storeScope = "*";

    public boolean isOnSale() {
        return "ON_SALE".equals(saleStatus);
    }

    public boolean isAvailableInStore(String storeCode) {
        if (storeScope == null || storeScope.isEmpty() || "*".equals(storeScope)) {
            return true;
        }
        if (storeCode == null) {
            return false;
        }
        List<String> scopes = new ArrayList<>();
        for (String scope : storeScope.split(",")) {
            scopes.add(scope.trim());
        }
        return scopes.contains(storeCode);
    }
}
