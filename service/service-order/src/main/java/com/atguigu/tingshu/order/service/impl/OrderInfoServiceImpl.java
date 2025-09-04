package com.atguigu.tingshu.order.service.impl;

import com.alibaba.fastjson.JSON;
import com.atguigu.tingshu.account.client.UserAccountFeignClient;
import com.atguigu.tingshu.album.client.AlbumInfoFeignClient;
import com.atguigu.tingshu.album.client.TrackInfoFeignClient;
import com.atguigu.tingshu.common.constant.KafkaConstant;
import com.atguigu.tingshu.common.constant.RedisConstant;
import com.atguigu.tingshu.common.constant.SystemConstant;
import com.atguigu.tingshu.common.execption.GuiguException;
import com.atguigu.tingshu.common.result.Result;
import com.atguigu.tingshu.common.result.ResultCodeEnum;
import com.atguigu.tingshu.common.service.KafkaService;
import com.atguigu.tingshu.common.util.AuthContextHolder;
import com.atguigu.tingshu.model.album.AlbumInfo;
import com.atguigu.tingshu.model.album.TrackInfo;
import com.atguigu.tingshu.model.order.OrderDerate;
import com.atguigu.tingshu.model.order.OrderDetail;
import com.atguigu.tingshu.model.order.OrderInfo;
import com.atguigu.tingshu.model.user.VipServiceConfig;
import com.atguigu.tingshu.order.config.DelayTaskConfig;
import com.atguigu.tingshu.order.helper.SignHelper;
import com.atguigu.tingshu.order.mapper.OrderDerateMapper;
import com.atguigu.tingshu.order.mapper.OrderDetailMapper;
import com.atguigu.tingshu.order.mapper.OrderInfoMapper;
import com.atguigu.tingshu.order.service.OrderInfoService;
import com.atguigu.tingshu.user.client.UserInfoFeignClient;
import com.atguigu.tingshu.user.client.VipServiceConfigFeignClient;
import com.atguigu.tingshu.vo.account.AccountLockResultVo;
import com.atguigu.tingshu.vo.account.AccountLockVo;
import com.atguigu.tingshu.vo.order.OrderDerateVo;
import com.atguigu.tingshu.vo.order.OrderDetailVo;
import com.atguigu.tingshu.vo.order.OrderInfoVo;
import com.atguigu.tingshu.vo.order.TradeVo;
import com.atguigu.tingshu.vo.user.UserInfoVo;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.Assert;
import org.springframework.util.CollectionUtils;

import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.DelayQueue;
import java.util.concurrent.Delayed;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Slf4j
@Service
@SuppressWarnings({"unchecked", "rawtypes"})
public class OrderInfoServiceImpl extends ServiceImpl<OrderInfoMapper, OrderInfo> implements OrderInfoService {

    @Autowired
    private OrderInfoMapper orderInfoMapper;

    @Autowired
    private OrderDetailMapper detailMapper;

    @Autowired
    private OrderDerateMapper derateMapper;

    @Resource
    private VipServiceConfigFeignClient vipServiceConfigFeignClient;

    @Autowired
    private RedisTemplate redisTemplate;

    @Resource
    private UserInfoFeignClient userInfoFeignClient;

    @Resource
    private AlbumInfoFeignClient albumInfoFeignClient;


    @Resource
    private TrackInfoFeignClient trackInfoFeignClient;

    @Resource
    private UserAccountFeignClient userAccountFeignClient;

    @Autowired
    private KafkaService kafkaService;

    @Autowired
    private DelayQueue<DelayTaskConfig.DelayTask> delayQueue;

    @Override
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

        if (StringUtils.equals(SystemConstant.ORDER_ITEM_TYPE_ALBUM, tradeVo.getItemType())) {
            // 调用用户的接口判断是否已购买过该专辑
            Long albumId = tradeVo.getItemId();
            Result<Boolean> paidAlbumResult = this.userInfoFeignClient.isPaidAlbum(albumId);
            Assert.notNull(paidAlbumResult, "专辑订单确认页时，获取购买专辑信息失败！");
            Boolean isPaid = paidAlbumResult.getData();
            if (isPaid != null && isPaid){
                // 提示不可重复购买
                throw new GuiguException(ResultCodeEnum.ILLEGAL_REQUEST);
            }

            // 根据专辑id查询专辑
            Result<AlbumInfo> albumInfoResult = this.albumInfoFeignClient.getAlbumInfo(albumId);
            Assert.notNull(albumInfoResult, "专辑订单确认页时，获取专辑信息失败！");
            AlbumInfo albumInfo = albumInfoResult.getData();
            Assert.notNull(albumInfo, "专辑订单确认页时，对应的专辑不存在！");

            // 根据用户id查询用户
            Long userId = AuthContextHolder.getUserId();
            Result<UserInfoVo> userInfoVoResult = this.userInfoFeignClient.getUserById(userId);
            Assert.notNull(userInfoVoResult, "专辑订单确认页时，获取登录用户的信息失败！");
            UserInfoVo userInfoVo = userInfoVoResult.getData();
            Assert.notNull(userInfoVo, "专辑订单确认页时，获取登录用户的信息异常！");

            // 判断用户的vip状态，不同状态金额不同
            BigDecimal discount = albumInfo.getDiscount();
            BigDecimal vipDiscount = albumInfo.getVipDiscount();
            // 如果是-1 直接取值10
            if (vipDiscount.compareTo(new BigDecimal(-1)) == 0){
                vipDiscount = new BigDecimal(10);
            }
            if (discount.compareTo(new BigDecimal(-1)) == 0){
                discount = new BigDecimal(10);
            }
            // 如果是未过期vip则取vip折扣
            if (userInfoVo.getIsVip().intValue() == 1
                    && userInfoVo.getVipExpireTime().after(new Date())){
                discount = vipDiscount.divide(new BigDecimal(10));
            } else {
                //普通用户的折扣
                discount = discount.divide(new BigDecimal(10));
            }

            // 计算价格
            BigDecimal originAmount = albumInfo.getPrice();
            BigDecimal orderAmount = originAmount.multiply(discount);
            BigDecimal derateAmount = originAmount.subtract(orderAmount);
            // 设置金额信息
            orderInfoVo.setOriginalAmount(originAmount);
            orderInfoVo.setDerateAmount(derateAmount);
            orderInfoVo.setOrderAmount(orderAmount);

            // 组装订单详情信息
            List<OrderDetailVo> orderDetailVoList = Arrays.asList(
                    new OrderDetailVo()
                            .setItemId(albumId)
                            .setItemName(albumInfo.getAlbumTitle())
                            .setItemPrice(orderAmount).setItemUrl(albumInfo.getCoverUrl())
            );
            orderInfoVo.setOrderDetailVoList(orderDetailVoList);

            // 组装减免信息
            orderInfoVo.setOrderDerateVoList(Arrays.asList(
                    new OrderDerateVo().setDerateType(SystemConstant.ORDER_DERATE_ALBUM_DISCOUNT).setDerateAmount(derateAmount)
            ));

        } else if (StringUtils.equals(SystemConstant.ORDER_ITEM_TYPE_TRACK, tradeVo.getItemType())){

            Long trackId = tradeVo.getItemId();

            // 判断声音数量是否大于0
            Integer count = tradeVo.getTrackCount();
            if (count <= 0){
                throw new GuiguException(ResultCodeEnum.ILLEGAL_REQUEST);
            }

            // 根据声音id查询声音
            Result<TrackInfo> trackInfoResult = this.trackInfoFeignClient.getTrackInfo(trackId);
            Assert.notNull(trackInfoResult, "声音订单确认页时，获取声音信息失败！");
            TrackInfo trackInfo = trackInfoResult.getData();
            Assert.notNull(trackInfo, "声音订单确认页时，对应的声音不存在！");

            // 根据声音中的专辑id查询专辑
            Result<AlbumInfo> albumInfoResult = this.albumInfoFeignClient.getAlbumInfo(trackInfo.getAlbumId());
            Assert.notNull(albumInfoResult, "声音订单确认页时，获取专辑信息失败！");
            AlbumInfo albumInfo = albumInfoResult.getData();

            // 计算出订单价格
            orderInfoVo.setOriginalAmount(albumInfo.getPrice().multiply(new BigDecimal(count)));
            orderInfoVo.setOrderAmount(orderInfoVo.getOriginalAmount());
            orderInfoVo.setDerateAmount(new BigDecimal("0.00"));

            // 查询本次购买的声音列表
            Result<List<TrackInfo>> buyTracksResult = this.trackInfoFeignClient.getBuyTracks(trackId, count);
            Assert.notNull(buyTracksResult, "声音订单确认页时，获取购买的声音列表失败！");
            List<TrackInfo> trackInfos = buyTracksResult.getData();

            // 组装出订单详情
            orderInfoVo.setOrderDetailVoList(trackInfos.stream().map(track -> {
                OrderDetailVo detailVo = new OrderDetailVo();
                detailVo.setItemId(track.getId());
                detailVo.setItemName(track.getTrackTitle());
                detailVo.setItemUrl(track.getCoverUrl());
                detailVo.setItemPrice(albumInfo.getPrice());
                return detailVo;
            }).collect(Collectors.toList()));

        } else if (StringUtils.equals(SystemConstant.ORDER_ITEM_TYPE_VIP, tradeVo.getItemType())){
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

        // 时间戳
        orderInfoVo.setTimestamp(SignHelper.getTimestamp());
        // 签名
        orderInfoVo.setSign(SignHelper.getSign(JSON.parseObject(JSON.toJSONString(orderInfoVo), HashMap.class)));

        return orderInfoVo;
    }

    @Transactional
    @Override
    public void submitOrder(OrderInfoVo orderInfoVo) {

        // 1. 验签
        HashMap map = JSON.parseObject(JSON.toJSONString(orderInfoVo), HashMap.class);
        // 为了保证验签通过，需要把支付方式设置回默认的支付方式
        map.put("payWay", SystemConstant.ORDER_PAY_WAY_WEIXIN);
        SignHelper.checkSign(map);

        // 2. 保证幂等性：判断redis中是否存在tradeNo，如果存在应该立马删除，并保证原子性
        String tradeNo = orderInfoVo.getTradeNo();
        String script = "if redis.call('get', KEYS[1]) == ARGV[1] " +
                "then " +
                "   return redis.call('del', KEYS[1]) " +
                "else " +
                "   return 0 " +
                "end";
        Boolean flag = (Boolean)this.redisTemplate.execute(new DefaultRedisScript(script, Boolean.class), Arrays.asList(RedisConstant.ORDER_CONFIRM_PREFIX + tradeNo), tradeNo);
        if (!flag){
            throw new GuiguException(ResultCodeEnum.REPEAT_SUBMIT);
        }

        // 3.判断是否余额支付
        if (!StringUtils.equals(SystemConstant.ORDER_PAY_WAY_ACCOUNT, orderInfoVo.getPayWay())){
            // 4.保存订单
            this.saveOrder(orderInfoVo);
            return;
        }

        // 余额支付时，先验余额锁余额
        Long userId = AuthContextHolder.getUserId();
        AccountLockVo accountLockVo = new AccountLockVo();
        accountLockVo.setOrderNo(orderInfoVo.getTradeNo());
        accountLockVo.setAmount(orderInfoVo.getOrderAmount());
        accountLockVo.setUserId(userId);
        // 取订单明细中的第一条记录中的标题
        List<OrderDetailVo> orderDetailVoList = orderInfoVo.getOrderDetailVoList();
        if (!CollectionUtils.isEmpty(orderDetailVoList)){
            accountLockVo.setContent(orderDetailVoList.get(0).getItemName());
        }
        Result<AccountLockResultVo> result = this.userAccountFeignClient.checkLock(accountLockVo);
        if (!ResultCodeEnum.SUCCESS.getCode().equals(result.getCode())){
            throw new RuntimeException("余额不足！");
        }

        try {
            // 保存订单
            this.saveOrder(orderInfoVo);

            // 保存订单成功，扣减余额
            this.kafkaService.sendMsg(KafkaConstant.QUEUE_ORDER_SUCCESS, orderInfoVo.getTradeNo());
        } catch (Exception e) {
            // 保存订单失败，解锁余额
            this.kafkaService.sendMsg(KafkaConstant.QUEUE_ORDER_FAILURE, orderInfoVo.getTradeNo());
            throw new RuntimeException(e);
        }
    }

    @Override
    public OrderInfo getOrderInfo(String orderNo) {

        // 根据订单编号查询订单
        OrderInfo orderInfo = this.getOne(new LambdaQueryWrapper<OrderInfo>().eq(OrderInfo::getOrderNo, orderNo));
        if (orderInfo == null){
            return null;
        }

        // 查询订单详情
        List<OrderDetail> orderDetails = this.detailMapper
                .selectList(new LambdaQueryWrapper<OrderDetail>().eq(OrderDetail::getOrderId, orderInfo.getId()));
        orderInfo.setOrderDetailList(orderDetails);
        // 订单减免信息
        List<OrderDerate> orderDerates = this.derateMapper
                .selectList(new LambdaQueryWrapper<OrderDerate>().eq(OrderDerate::getOrderId, orderInfo.getId()));
        orderInfo.setOrderDerateList(orderDerates);

        // 设置支付状态的名称及支付方式的名称
        orderInfo.setOrderStatusName(getOrderStatusName(orderInfo.getOrderStatus()));
        orderInfo.setPayWayName(getPayWayName(orderInfo.getPayWay()));

        return orderInfo;
    }

    @Override
    public Page<OrderInfo> findOrderPage(Integer page, Integer limit) {

        Page<OrderInfo> orderInfoPage = this.page(new Page<>(page, limit), new LambdaQueryWrapper<OrderInfo>()
                .eq(OrderInfo::getUserId, AuthContextHolder.getUserId()).orderByDesc(OrderInfo::getId));

        if (orderInfoPage == null) {
            return null;
        }

        List<OrderInfo> records = orderInfoPage.getRecords();
        records.forEach(order -> {
            // 查询订单详情
            List<OrderDetail> orderDetails = this.detailMapper.selectList(new LambdaQueryWrapper<OrderDetail>().eq(OrderDetail::getOrderId, order.getId()));
            order.setOrderDetailList(orderDetails);
            // 订单减免信息
            List<OrderDerate> orderDerates = this.derateMapper.selectList(new LambdaQueryWrapper<OrderDerate>().eq(OrderDerate::getOrderId, order.getId()));
            order.setOrderDerateList(orderDerates);

            // 设置支付状态的名称及支付方式的名称
            order.setOrderStatusName(getOrderStatusName(order.getOrderStatus()));
            order.setPayWayName(getPayWayName(order.getPayWay()));
        });

        return orderInfoPage;
    }

    private String getOrderStatusName(String orderStatus){
        switch (orderStatus){
            case SystemConstant.ORDER_STATUS_UNPAID -> {
                return "未支付";
            }
            case SystemConstant.ORDER_STATUS_PAID -> {
                return "已支付";
            }
            case SystemConstant.ORDER_STATUS_CANCEL -> {
                return "已取消";
            }
        }
        return "未知";
    }

    private String getPayWayName(String payway){
        switch (payway){
            case SystemConstant.ORDER_PAY_WAY_WEIXIN -> {
                return "微信支付";
            }
            case SystemConstant.ORDER_PAY_WAY_ALIPAY -> {
                return "支付宝支付";
            }
            case SystemConstant.ORDER_PAY_WAY_ACCOUNT -> {
                return "余额支付";
            }
        }
        return "未知";
    }

    public void saveOrder(OrderInfoVo orderInfoVo){

        Long userId = AuthContextHolder.getUserId();
        // 获取订单明细，如果为空则直接抛出异常
        List<OrderDetailVo> orderDetailVoList = orderInfoVo.getOrderDetailVoList();
        if (CollectionUtils.isEmpty(orderDetailVoList)){
            throw new GuiguException(ResultCodeEnum.ILLEGAL_REQUEST);
        }

        // 保存订单表
        OrderInfo orderInfo = new OrderInfo();
        BeanUtils.copyProperties(orderInfoVo, orderInfo);
        orderInfo.setUserId(userId);
        orderInfo.setOrderTitle(orderDetailVoList.get(0).getItemName());
        orderInfo.setOrderNo(orderInfoVo.getTradeNo());
        orderInfo.setOrderStatus(SystemConstant.ORDER_STATUS_UNPAID);
        this.save(orderInfo);
        Long orderId = orderInfo.getId(); // 主键回写获取订单的id

        // 保存订单明细表
        orderDetailVoList.forEach(orderDetailVo -> {
            OrderDetail orderDetail = new OrderDetail();
            BeanUtils.copyProperties(orderDetailVo, orderDetail);
            orderDetail.setOrderId(orderId);
            this.detailMapper.insert(orderDetail);
        });

        // 保存订单减免表
        List<OrderDerateVo> orderDerateVoList = orderInfoVo.getOrderDerateVoList();
        if (CollectionUtils.isEmpty(orderDerateVoList)){
            return;
        }
        orderDerateVoList.forEach(orderDerateVo -> {
            OrderDerate orderDerate = new OrderDerate();
            BeanUtils.copyProperties(orderDerateVo, orderDerate);
            orderDerate.setOrderId(orderId);
            this.derateMapper.insert(orderDerate);
        });

        // 订单创建成功，不知道未来是否支付，最坏打算：将来定时关单
        this.delayQueue.put(new DelayTaskConfig.DelayTask(orderId));

//        int i = 1/0;
    }


}
