package com.atguigu.tingshu.order.template;

import com.atguigu.tingshu.album.client.AlbumInfoFeignClient;
import com.atguigu.tingshu.common.constant.SystemConstant;
import com.atguigu.tingshu.common.execption.GuiguException;
import com.atguigu.tingshu.common.result.Result;
import com.atguigu.tingshu.common.result.ResultCodeEnum;
import com.atguigu.tingshu.common.util.AuthContextHolder;
import com.atguigu.tingshu.model.album.AlbumInfo;
import com.atguigu.tingshu.user.client.UserInfoFeignClient;
import com.atguigu.tingshu.vo.order.OrderDerateVo;
import com.atguigu.tingshu.vo.order.OrderDetailVo;
import com.atguigu.tingshu.vo.order.OrderInfoVo;
import com.atguigu.tingshu.vo.order.TradeVo;
import com.atguigu.tingshu.vo.user.UserInfoVo;
import jakarta.annotation.Resource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.util.Assert;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Date;
import java.util.List;

@OrderConfirmBean(OrderConfirmType.ORDER_ALBUM)
public class AlbumOrderConfirmTemplate extends OrderConfirmTemplate{

    @Resource
    private UserInfoFeignClient userInfoFeignClient;

    @Resource
    private AlbumInfoFeignClient albumInfoFeignClient;

    @Autowired
    public AlbumOrderConfirmTemplate(RedisTemplate redisTemplate) {
        super(redisTemplate);
    }

    @Override
    public void confirm(OrderInfoVo orderInfoVo, TradeVo tradeVo) {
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
    }
}