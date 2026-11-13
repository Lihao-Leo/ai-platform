package ps.lylb.ai.api.server.util;

import com.alibaba.fastjson.JSONObject;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;


/**
 * @Description GoodsController 响应返回体
 * @author songdewei@01lb.com.cn
 * @date 2021-08-23 Time: 11:04:52
 */
public class Result extends ResponseEntity {

    public Result(HttpStatus status) {
        super(status);
    }

    public static ResponseEntity success(){
        JSONObject result = new JSONObject();
        result.put("data", "success");
        return ResponseEntity.ok(result);
    }

    public static ResponseEntity success(Object object){
        return ResponseEntity.ok(object);
    }

    public static ResponseEntity fail(HttpStatus status, Object object) {
        JSONObject result = new JSONObject();
        result.put("data", object);
        return ResponseEntity.status(status).body(result);
    }
}
