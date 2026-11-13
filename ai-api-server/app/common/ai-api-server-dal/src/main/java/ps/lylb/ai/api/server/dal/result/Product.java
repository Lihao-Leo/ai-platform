package ps.lylb.ai.api.server.dal.result;

import lombok.Data;

import java.io.Serializable;

/**
 * 商品信息实体
 *
 * @author: Chen
 * @date: 2026/4/21
 */
@Data
public class Product implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 商品id
     */
    private String id;

    /**
     * 商品品牌
     */
    private String brand;

    /**
     * 商品名称
     */
    private String itemName;

}
