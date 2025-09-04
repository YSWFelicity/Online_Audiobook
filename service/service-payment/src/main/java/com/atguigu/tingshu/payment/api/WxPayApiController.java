package com.atguigu.tingshu.payment.api;

import com.atguigu.tingshu.common.result.Result;
import com.atguigu.tingshu.payment.service.WxPayService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.web.servlet.filter.OrderedRequestContextFilter;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@Tag(name = "微信支付接口")
@RestController
@RequestMapping("api/payment/wxPay")
@Slf4j
public class WxPayApiController {

    @Autowired
    private WxPayService wxPayService;

    @PostMapping("createJsapi/{payType}/{orderNo}")
    public Result<Object> createJsapi(@PathVariable String payType, @PathVariable String orderNo){
        Map<String, Object> map = this.wxPayService.createJsapi(payType, orderNo);
        return Result.ok(map);
    }

    @PostMapping("async/notify")
    public ResponseEntity asyncNotify(HttpServletRequest request){
        ResponseEntity responseEntity = this.wxPayService.asyncNotify(request);
        return responseEntity;
    }

    @GetMapping("queryPayStatus/{orderNo}")
    public Result<Boolean> queryPayStatus(@PathVariable String orderNo){
        Boolean flag = this.wxPayService.queryPayStatus(orderNo);
        return Result.ok(flag);
    }
}