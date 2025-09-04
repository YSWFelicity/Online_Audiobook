package com.atguigu.tingshu.payment.service;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;

import java.util.Map;

public interface WxPayService {

    Map<String, Object> createJsapi(String payType, String orderNo);

    ResponseEntity asyncNotify(HttpServletRequest request);

    Boolean queryPayStatus(String orderNo);
}
