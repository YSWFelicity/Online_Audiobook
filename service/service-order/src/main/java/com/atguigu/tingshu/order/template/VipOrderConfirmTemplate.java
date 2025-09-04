package com.atguigu.tingshu.order.template;

import com.atguigu.tingshu.common.constant.SystemConstant;
import com.atguigu.tingshu.common.result.Result;
import com.atguigu.tingshu.model.user.VipServiceConfig;
import com.atguigu.tingshu.user.client.VipServiceConfigFeignClient;
import com.atguigu.tingshu.user.client.impl.VipServiceConfigDegradeFeignClient;
import com.atguigu.tingshu.vo.order.OrderDerateVo;
import com.atguigu.tingshu.vo.order.OrderDetailVo;
import com.atguigu.tingshu.vo.order.OrderInfoVo;
import com.atguigu.tingshu.vo.order.TradeVo;
import jakarta.annotation.Resource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.util.Assert;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@OrderConfirmBean(OrderConfirmType.ORDER_VIP)
public class VipOrderConfirmTemplate extends OrderConfirmTemplate{

    @Resource
    private VipServiceConfigFeignClient vipServiceConfigFeignClient;

    @Autowired
    public VipOrderConfirmTemplate(RedisTemplate redisTemplate) {
        super(redisTemplate);
    }

    @Override
    public void confirm(OrderInfoVo orderInfoVo, TradeVo tradeVo) {
        // 用户选择的vip套餐id
        Long itemId = tradeVo.getItemId();
        // 调用远程接口查询vip套餐
        Result<VipServiceConfig> vipServiceConfigResult = this.vipServiceConfigFeignClient.getVipServiceConfig(itemId);
        Assert.notNull(vipServiceConfigResult, "订单确认页时，获取vip套餐信息失败！");
        VipServiceConfig vipServiceConfig = vipServiceConfigResult.getData();
        Assert.notNull(vipServiceConfig, "订单确认页时，没有获取到对应的vip套餐信息");

        // 计算金额并设置
        orderInfoVo.setOriginalAmount(vipServiceConfig.getPrice()); // 初始金额
        orderInfoVo.setOrderAmount(vipServiceConfig.getDiscountPrice()); // 实付金额
        orderInfoVo.setDerateAmount(vipServiceConfig.getPrice().subtract(vipServiceConfig.getDiscountPrice())); // 减免金额

        // 组装订单详情：vip订单只有一个订单详情
        List<OrderDetailVo> orderDetailVoList = new ArrayList<>();
        OrderDetailVo orderDetailVo = new OrderDetailVo();
        orderDetailVoList.add(orderDetailVo);
        // 设置订单详情数据
        orderDetailVo.setItemId(itemId);
        orderDetailVo.setItemName(vipServiceConfig.getName());
        orderDetailVo.setItemUrl(vipServiceConfig.getImageUrl());
        orderDetailVo.setItemPrice(vipServiceConfig.getDiscountPrice());
        orderInfoVo.setOrderDetailVoList(orderDetailVoList);

        // 组装订单减免：目前只有一种优惠，如果减免金额大于0则需要减免信息
        if (orderInfoVo.getDerateAmount().compareTo(new BigDecimal(0)) > 0){
            List<OrderDerateVo> orderDerateVoList = new ArrayList<>();
            OrderDerateVo orderDerateVo = new OrderDerateVo();
            orderDerateVoList.add(orderDerateVo);
            // 设置减免信息
            orderDerateVo.setDerateType(SystemConstant.ORDER_DERATE_VIP_SERVICE_DISCOUNT);
            orderDerateVo.setDerateAmount(orderInfoVo.getDerateAmount());
            orderInfoVo.setOrderDerateVoList(orderDerateVoList);
        }
    }
}