package com.atguigu.tingshu.account.listener;

import com.atguigu.tingshu.account.mapper.RechargeInfoMapper;
import com.atguigu.tingshu.account.mapper.UserAccountDetailMapper;
import com.atguigu.tingshu.account.mapper.UserAccountMapper;
import com.atguigu.tingshu.account.service.UserAccountService;
import com.atguigu.tingshu.common.constant.KafkaConstant;
import com.atguigu.tingshu.common.constant.RedisConstant;
import com.atguigu.tingshu.common.constant.SystemConstant;
import com.atguigu.tingshu.common.service.KafkaService;
import com.atguigu.tingshu.model.account.RechargeInfo;
import com.atguigu.tingshu.model.account.UserAccountDetail;
import com.atguigu.tingshu.vo.account.AccountLockResultVo;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.annotation.RetryableTopic;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.retry.annotation.Backoff;
import org.springframework.retry.annotation.Retryable;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

@Slf4j
@Component
public class AccountListener {

    @Autowired
    private UserAccountService userAccountService;

    @Autowired
    private UserAccountMapper userAccountMapper;

    @Autowired
    private UserAccountDetailMapper detailMapper;

    @Autowired
    private KafkaService kafkaService;

    @Autowired
    private RedisTemplate redisTemplate;

    @Autowired
    private RechargeInfoMapper rechargeInfoMapper;

    @RetryableTopic(backoff = @Backoff(2000))
    @KafkaListener(topics = KafkaConstant.QUEUE_USER_REGISTER)
    public void listen(String userId, Acknowledgment ack){

        // 如果是空消息直接确认掉，后续不用再执行
        if (StringUtils.isBlank(userId)) {
            ack.acknowledge();
            return;
        }

        // 初始化账户
        this.userAccountService.saveAccount(Long.valueOf(userId));

        ack.acknowledge();// 手动确认
    }

    @KafkaListener(topics = KafkaConstant.QUEUE_ORDER_SUCCESS)
    public void orderSuccess(String orderNo, Acknowledgment ack){

        // 如果是空消息直接确认掉，后续不用再执行
        if (StringUtils.isBlank(orderNo)) {
            ack.acknowledge();
            return;
        }

        /// 扣减余额
        // 保证幂等性：一个订单只能扣减一次
        Boolean flag = this.redisTemplate.opsForValue().setIfAbsent(RedisConstant.ACCOUNT_IDEM_MINUS_PREFIX + orderNo, "", RedisConstant.CACHE_TIMEOUT, TimeUnit.SECONDS);
        if (!flag){
            ack.acknowledge();
            return;
        }

        // 查询锁定信息的缓存
        AccountLockResultVo lockResultVo = (AccountLockResultVo)this.redisTemplate.opsForValue().get(RedisConstant.ACCOUNT_LOCK_PREFIX + orderNo);
        if (lockResultVo == null){
            ack.acknowledge();
            return;
        }

        // 扣减余额
        if (this.userAccountMapper.minus(lockResultVo.getUserId(), lockResultVo.getAmount()) == 1) {
            // 记录账户变化明细
            UserAccountDetail userAccountDetail = new UserAccountDetail();
            BeanUtils.copyProperties(lockResultVo, userAccountDetail);
            userAccountDetail.setTitle("扣减余额：" + lockResultVo.getContent());
            userAccountDetail.setTradeType(SystemConstant.ACCOUNT_TRADE_TYPE_MINUS);
            userAccountDetail.setOrderNo(orderNo);
            this.detailMapper.insert(userAccountDetail);

            // 删除锁定信息的缓存
            this.redisTemplate.delete(RedisConstant.ACCOUNT_LOCK_PREFIX + orderNo);

            // 发送消息给kafka
            this.kafkaService.sendMsg(KafkaConstant.QUEUE_ORDER_PAY_SUCCESS, orderNo);
        } else {
            log.error("扣减余额未知原因失败！");
        }

        ack.acknowledge();// 手动确认
    }

    @KafkaListener(topics = KafkaConstant.QUEUE_ORDER_FAILURE)
    public void orderFail(String orderNo, Acknowledgment ack){

        // 如果是空消息直接确认掉，后续不用再执行
        if (StringUtils.isBlank(orderNo)) {
            ack.acknowledge();
            return;
        }

        // 保证幂等性
        Boolean flag = this.redisTemplate.opsForValue().setIfAbsent(RedisConstant.ACCOUNT_IDEM_UNLOCK_PREFIX + orderNo, "", RedisConstant.CACHE_TIMEOUT, TimeUnit.SECONDS);
        if (!flag){
            ack.acknowledge();
            return;
        }

        // 根据订单编号查询锁定信息的缓存
        AccountLockResultVo lockResultVo = (AccountLockResultVo)this.redisTemplate.opsForValue().get(RedisConstant.ACCOUNT_LOCK_PREFIX + orderNo);

        // 判断锁定信息的缓存是否为空
        if (lockResultVo == null){
            ack.acknowledge();
            return;
        }

        // 解锁余额
        if (this.userAccountMapper.unlock(lockResultVo.getUserId(), lockResultVo.getAmount()) == 1) {
            // 记录账户变化明细
            UserAccountDetail userAccountDetail = new UserAccountDetail();
            BeanUtils.copyProperties(lockResultVo, userAccountDetail);
            userAccountDetail.setTitle("解锁余额：" + lockResultVo.getContent());
            userAccountDetail.setTradeType(SystemConstant.ACCOUNT_TRADE_TYPE_UNLOCK);
            userAccountDetail.setOrderNo(orderNo);
            this.detailMapper.insert(userAccountDetail);

            // 删除锁定信息的缓存
            this.redisTemplate.delete(RedisConstant.ACCOUNT_LOCK_PREFIX + orderNo);
        } else {
            // 记录日志，或者记录到一张表，将来通过定时任务同一进行处理
            log.error("解锁账户余额失败！账户的用户id：{}，金额：{}", lockResultVo.getUserId(), lockResultVo.getAmount());
        }

        ack.acknowledge();// 手动确认
    }

    @KafkaListener(topics = KafkaConstant.QUEUE_RECHARGE_PAY_SUCCESS)
    public void rechargeSuccess(String orderNo, Acknowledgment ack){
        // 如果是空消息直接确认掉，后续不用再执行
        if (StringUtils.isBlank(orderNo)) {
            ack.acknowledge();
            return;
        }

        // 1.充值记录更新为已支付
        RechargeInfo rechargeInfo = this.rechargeInfoMapper.selectOne(new LambdaQueryWrapper<RechargeInfo>().eq(RechargeInfo::getOrderNo, orderNo));
        rechargeInfo.setRechargeStatus(SystemConstant.ORDER_STATUS_PAID);
        this.rechargeInfoMapper.updateById(rechargeInfo);

        // 2.给账户加金额
        this.userAccountMapper.plus(rechargeInfo.getUserId(), rechargeInfo.getRechargeAmount());

        // 3.记录账户明细
        UserAccountDetail userAccountDetail = new UserAccountDetail();
        userAccountDetail.setUserId(rechargeInfo.getUserId());
        userAccountDetail.setAmount(rechargeInfo.getRechargeAmount());
        userAccountDetail.setTitle("账户充值");
        userAccountDetail.setOrderNo(rechargeInfo.getOrderNo());
        userAccountDetail.setTradeType(SystemConstant.ACCOUNT_TRADE_TYPE_DEPOSIT);
        this.detailMapper.insert(userAccountDetail);
    }
}