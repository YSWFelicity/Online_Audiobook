package com.atguigu.tingshu.order.template;

import com.atguigu.tingshu.album.client.AlbumInfoFeignClient;
import com.atguigu.tingshu.album.client.TrackInfoFeignClient;
import com.atguigu.tingshu.common.execption.GuiguException;
import com.atguigu.tingshu.common.result.Result;
import com.atguigu.tingshu.common.result.ResultCodeEnum;
import com.atguigu.tingshu.model.album.AlbumInfo;
import com.atguigu.tingshu.model.album.TrackInfo;
import com.atguigu.tingshu.vo.order.OrderDetailVo;
import com.atguigu.tingshu.vo.order.OrderInfoVo;
import com.atguigu.tingshu.vo.order.TradeVo;
import jakarta.annotation.Resource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.util.Assert;

import java.math.BigDecimal;
import java.util.List;
import java.util.stream.Collectors;

@OrderConfirmBean(OrderConfirmType.ORDER_TRACK)
public class TrackOrderConfirmTemplate extends OrderConfirmTemplate {

    @Resource
    private TrackInfoFeignClient trackInfoFeignClient;

    @Resource
    private AlbumInfoFeignClient albumInfoFeignClient;

    @Autowired
    public TrackOrderConfirmTemplate(RedisTemplate redisTemplate) {
        super(redisTemplate);
    }

    @Override
    public void confirm(OrderInfoVo orderInfoVo, TradeVo tradeVo) {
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
    }
}