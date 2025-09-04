package com.atguigu.tingshu.payment.service.impl;

import com.alibaba.fastjson.JSON;
import com.atguigu.tingshu.account.client.RechargeInfoFeignClient;
import com.atguigu.tingshu.common.constant.SystemConstant;
import com.atguigu.tingshu.common.result.Result;
import com.atguigu.tingshu.common.util.AuthContextHolder;
import com.atguigu.tingshu.model.account.RechargeInfo;
import com.atguigu.tingshu.model.order.OrderInfo;
import com.atguigu.tingshu.model.payment.PaymentInfo;
import com.atguigu.tingshu.order.client.OrderInfoFeignClient;
import com.atguigu.tingshu.payment.mapper.PaymentInfoMapper;
import com.atguigu.tingshu.payment.service.PaymentInfoService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.wechat.pay.java.service.payments.model.Transaction;
import jakarta.annotation.Resource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;

import java.util.Date;

@Service
@SuppressWarnings({"unchecked", "rawtypes"})
public class PaymentInfoServiceImpl extends ServiceImpl<PaymentInfoMapper, PaymentInfo> implements PaymentInfoService {

    @Resource
    private OrderInfoFeignClient orderInfoFeignClient;

    @Resource
    private RechargeInfoFeignClient rechargeInfoFeignClient;

    public PaymentInfo savePaymentInfo(String payType, String orderNo){
        // 先查询对账记录是否已存在，如果已存在则返回已有的
        PaymentInfo paymentInfo = this.getOne(new LambdaQueryWrapper<PaymentInfo>().eq(PaymentInfo::getOrderNo, orderNo));
        if (paymentInfo != null){
            return paymentInfo;
        }
        // 如果不存在则新增一个对账记录
        paymentInfo = new PaymentInfo();
        Long userId = AuthContextHolder.getUserId();
        paymentInfo.setUserId(userId);
        paymentInfo.setOrderNo(orderNo);
        paymentInfo.setPaymentType(payType);
        // 判断订单类型
        if (payType.equals(SystemConstant.PAYMENT_TYPE_ORDER)){
            // 根据订单编号查询订单
            Result<OrderInfo> orderInfoResult = this.orderInfoFeignClient.getOrderInfo(orderNo);
            Assert.notNull(orderInfoResult, "记录对账记录时，获取订单信息失败！");
            OrderInfo orderInfo = orderInfoResult.getData();
            paymentInfo.setPayWay(orderInfo.getPayWay());
            paymentInfo.setAmount(orderInfo.getOrderAmount());
            paymentInfo.setContent(orderInfo.getOrderTitle());
        } else if (payType.equals(SystemConstant.PAYMENT_TYPE_RECHARGE)){
            // 根据充值编号查询充值
            Result<RechargeInfo> rechargeInfoResult = this.rechargeInfoFeignClient.getRechargeInfo(orderNo);
            Assert.notNull(rechargeInfoResult, "记录对账记录时，获取充值信息失败！");
            RechargeInfo rechargeInfo = rechargeInfoResult.getData();
            paymentInfo.setPayWay(rechargeInfo.getPayWay());
            paymentInfo.setAmount(rechargeInfo.getRechargeAmount());
            paymentInfo.setContent("账户充值");
        }
        paymentInfo.setPaymentStatus(SystemConstant.PAYMENT_STATUS_UNPAID);
        this.save(paymentInfo);
        return paymentInfo;
    }

    @Override
    public PaymentInfo updatePaymentStatus(Transaction transaction) {
        String orderNo = transaction.getOutTradeNo();
        PaymentInfo paymentInfo = this.getOne(new LambdaQueryWrapper<PaymentInfo>().eq(PaymentInfo::getOrderNo, orderNo));

        // 更新：支付流水号 支付状态 回调时间 回调内容
        paymentInfo.setOutTradeNo(transaction.getTransactionId());
        paymentInfo.setPaymentStatus(SystemConstant.PAYMENT_STATUS_PAID);
        paymentInfo.setCallbackTime(new Date());
        paymentInfo.setCallbackContent(JSON.toJSONString(transaction));
        this.updateById(paymentInfo);

        return paymentInfo;
    }
}