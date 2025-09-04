package com.atguigu.tingshu.order.listener;

import com.alibaba.fastjson.JSON;
import com.atguigu.tingshu.common.constant.KafkaConstant;
import com.atguigu.tingshu.common.constant.SystemConstant;
import com.atguigu.tingshu.common.service.KafkaService;
import com.atguigu.tingshu.model.order.OrderDetail;
import com.atguigu.tingshu.model.order.OrderInfo;
import com.atguigu.tingshu.order.config.DelayTaskConfig;
import com.atguigu.tingshu.order.mapper.OrderDetailMapper;
import com.atguigu.tingshu.order.mapper.OrderInfoMapper;
import com.atguigu.tingshu.vo.user.UserPaidRecordVo;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.PostConstruct;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

import java.util.List;
import java.util.concurrent.DelayQueue;
import java.util.stream.Collectors;

@Component
public class OrderListener {

    @Autowired
    private OrderInfoMapper orderInfoMapper;

    @Autowired
    private OrderDetailMapper detailMapper;

    @Autowired
    private KafkaService kafkaService;

    @Autowired
    private DelayQueue<DelayTaskConfig.DelayTask> delayQueue;

    @KafkaListener(topics = KafkaConstant.QUEUE_ORDER_PAY_SUCCESS)
    public void paySuccess(String orderNo){

        if (StringUtils.isBlank(orderNo)){
            return;
        }

        // 本身具备幂等性，所以不需要考虑幂等性问题
        // 更新订单状态为已支付状态
        OrderInfo orderInfo = this.orderInfoMapper.selectOne(new LambdaQueryWrapper<OrderInfo>().eq(OrderInfo::getOrderNo, orderNo));
        orderInfo.setOrderStatus(SystemConstant.ORDER_STATUS_PAID);
        if (this.orderInfoMapper.updateById(orderInfo) == 1) {
            // 发送消息给kafka
            UserPaidRecordVo userPaidRecordVo = new UserPaidRecordVo();
            userPaidRecordVo.setOrderNo(orderNo);
            userPaidRecordVo.setUserId(orderInfo.getUserId());
            userPaidRecordVo.setItemType(orderInfo.getItemType());
            // 根据订单id查询订单详情
            List<OrderDetail> orderDetails = this.detailMapper.selectList(new LambdaQueryWrapper<OrderDetail>().eq(OrderDetail::getOrderId, orderInfo.getId()));
            if (!CollectionUtils.isEmpty(orderDetails)){
                userPaidRecordVo.setItemIdList(orderDetails.stream().map(OrderDetail::getItemId).collect(Collectors.toList()));
            }
            this.kafkaService.sendMsg(KafkaConstant.QUEUE_USER_PAY_RECORD, JSON.toJSONString(userPaidRecordVo));
        } else {
            // TODO：把钱退回去
        }
    }

    @PostConstruct
    public void closeOrder(){
        // 建议使用线程池
        new Thread(() -> {
            // 从延时队列中获取消息
            while (true){
                try {
                    DelayTaskConfig.DelayTask delayTask = this.delayQueue.take();
                    Long orderId = delayTask.getOrderId();
                    OrderInfo orderInfo = new OrderInfo();
                    orderInfo.setOrderStatus(SystemConstant.ORDER_STATUS_CANCEL);
                    // 更新时，需要判断订单是否已支付，如果未支付才能取消
                    this.orderInfoMapper.update(orderInfo,
                            new LambdaUpdateWrapper<OrderInfo>()
                                    .eq(OrderInfo::getId, orderId).eq(OrderInfo::getOrderStatus, SystemConstant.ORDER_STATUS_UNPAID));
                } catch (InterruptedException e) {
                    throw new RuntimeException(e);
                }
            }
        }).start();
    }
}
