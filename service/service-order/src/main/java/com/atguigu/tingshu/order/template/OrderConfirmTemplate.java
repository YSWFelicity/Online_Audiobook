package com.atguigu.tingshu.order.template;

import com.alibaba.fastjson.JSON;
import com.atguigu.tingshu.common.constant.RedisConstant;
import com.atguigu.tingshu.common.constant.SystemConstant;
import com.atguigu.tingshu.common.execption.GuiguException;
import com.atguigu.tingshu.common.result.ResultCodeEnum;
import com.atguigu.tingshu.order.helper.SignHelper;
import com.atguigu.tingshu.vo.order.OrderInfoVo;
import com.atguigu.tingshu.vo.order.TradeVo;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;

import java.util.*;
import java.util.concurrent.TimeUnit;

public abstract class OrderConfirmTemplate {

    private RedisTemplate redisTemplate;

    public OrderConfirmTemplate(RedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    public OrderInfoVo trade(TradeVo tradeVo) {

        OrderInfoVo orderInfoVo = new OrderInfoVo();
        // 生成防重的唯一标识 同时缓存到redis
        orderInfoVo.setTradeNo(IdWorker.getIdStr());
        this.redisTemplate.opsForValue().set(RedisConstant.ORDER_CONFIRM_PREFIX + orderInfoVo.getTradeNo(), orderInfoVo.getTradeNo(), RedisConstant.CACHE_TIMEOUT, TimeUnit.SECONDS);

        // 默认支付方式
        orderInfoVo.setPayWay(SystemConstant.ORDER_PAY_WAY_WEIXIN);
        // 订单类型
        orderInfoVo.setItemType(tradeVo.getItemType());

        // vo如果为空则直接抛出异常
        if (tradeVo == null){
            throw new GuiguException(ResultCodeEnum.ILLEGAL_REQUEST);
        }

        this.confirm(orderInfoVo, tradeVo);

        // 时间戳
        orderInfoVo.setTimestamp(SignHelper.getTimestamp());
        // 签名
        orderInfoVo.setSign(SignHelper.getSign(JSON.parseObject(JSON.toJSONString(orderInfoVo), HashMap.class)));

        return orderInfoVo;
    }

    public abstract void confirm(OrderInfoVo orderInfoVo, TradeVo tradeVo);
}