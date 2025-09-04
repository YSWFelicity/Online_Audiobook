package com.atguigu.tingshu.order.template;

import org.springframework.stereotype.Component;

import java.lang.annotation.*;

@Component
@Target({ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface OrderConfirmBean {

    OrderConfirmType value();
}