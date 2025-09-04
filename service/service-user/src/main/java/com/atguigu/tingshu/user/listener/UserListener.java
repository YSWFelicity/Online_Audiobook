package com.atguigu.tingshu.user.listener;

import com.alibaba.fastjson.JSON;
import com.atguigu.tingshu.album.client.TrackInfoFeignClient;
import com.atguigu.tingshu.common.constant.KafkaConstant;
import com.atguigu.tingshu.common.constant.SystemConstant;
import com.atguigu.tingshu.common.result.Result;
import com.atguigu.tingshu.common.service.KafkaService;
import com.atguigu.tingshu.model.album.TrackInfo;
import com.atguigu.tingshu.model.user.*;
import com.atguigu.tingshu.user.mapper.*;
import com.atguigu.tingshu.vo.album.AlbumStatMqVo;
import com.atguigu.tingshu.vo.album.TrackStatMqVo;
import com.atguigu.tingshu.vo.user.UserPaidRecordVo;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import jakarta.annotation.Resource;
import org.apache.commons.lang3.StringUtils;
import org.joda.time.LocalDateTime;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.util.Assert;
import org.springframework.util.CollectionUtils;

import java.util.Date;
import java.util.List;

@Component
public class UserListener {

    @Autowired
    private UserPaidAlbumMapper paidAlbumMapper;

    @Autowired
    private UserPaidTrackMapper paidTrackMapper;

    @Autowired
    private UserVipServiceMapper vipServiceMapper;

    @Autowired
    private UserInfoMapper userInfoMapper;

    @Autowired
    private VipServiceConfigMapper vipServiceConfigMapper;

    @Resource
    private TrackInfoFeignClient trackInfoFeignClient;

    @Autowired
    private KafkaService kafkaService;

    @KafkaListener(topics = KafkaConstant.QUEUE_USER_PAY_RECORD)
    public void payRecord(String json){
        // 判断消息是否为空
        if (StringUtils.isBlank(json)) {

            return;
        }
        // 反序列化为UserPaidRecordVo对象
        UserPaidRecordVo userPaidRecordVo = JSON.parseObject(json, UserPaidRecordVo.class);
        Long userId = userPaidRecordVo.getUserId();
        List<Long> itemIdList = userPaidRecordVo.getItemIdList();
        String orderNo = userPaidRecordVo.getOrderNo();
        String itemType = userPaidRecordVo.getItemType();
        // 如果任何一个信息为空，则说明是否非法消息
        if (userId == null || CollectionUtils.isEmpty(itemIdList) || StringUtils.isBlank(orderNo) || StringUtils.isBlank(itemType)){
            return;
        }

        // 记录用户行为数据
        switch (itemType){
            case SystemConstant.ORDER_ITEM_TYPE_ALBUM:
                // 保证幂等性：同一个用户买同一个专辑只能买一次
                Long albumId = itemIdList.get(0);
                UserPaidAlbum userPaidAlbum = this.paidAlbumMapper.selectOne(new LambdaQueryWrapper<UserPaidAlbum>()
                        .eq(UserPaidAlbum::getUserId, userId).eq(UserPaidAlbum::getAlbumId, albumId));
                if (userPaidAlbum != null){
                    return; // 如果该用户同一专辑已记录过，则直接结束
                }

                // 记录专辑购买明细
                userPaidAlbum = new UserPaidAlbum();
                userPaidAlbum.setOrderNo(orderNo);
                userPaidAlbum.setUserId(userId);
                userPaidAlbum.setAlbumId(albumId);
                if (this.paidAlbumMapper.insert(userPaidAlbum) == 1) {
                    // 发送消息给专辑服务记录专辑购买的统计信息
                    AlbumStatMqVo albumStatMqVo = new AlbumStatMqVo();
                    albumStatMqVo.setAlbumId(albumId);
                    albumStatMqVo.setCount(1);
                    albumStatMqVo.setBusinessNo(IdWorker.getIdStr());
                    albumStatMqVo.setStatType(SystemConstant.ALBUM_STAT_BUY);
                    this.kafkaService.sendMsg(KafkaConstant.QUEUE_ALBUM_STAT_UPDATE, JSON.toJSONString(albumStatMqVo));
                }
                break;
            case SystemConstant.ORDER_ITEM_TYPE_TRACK:
                // 保证记录的幂等性：根据订单编号查询该订单是否记录过，如果记录过则直接结束
                if (this.paidTrackMapper.selectCount(new LambdaQueryWrapper<UserPaidTrack>().eq(UserPaidTrack::getOrderNo, orderNo)) > 0) {
                    return;
                }

                // 根据第一个声音id查询声音可以获取到专辑的id
                Result<TrackInfo> trackInfoResult = this.trackInfoFeignClient.getTrackInfo(itemIdList.get(0));
                Assert.notNull(trackInfoResult, "声音购买明细：获取声音信息失败");
                TrackInfo trackInfo = trackInfoResult.getData();
                Assert.notNull(trackInfo, "声音购买明细：没有对应的声音");

                // 记录声音的购买明细
                itemIdList.forEach(trackId -> {
                    UserPaidTrack userPaidTrack = new UserPaidTrack();
                    userPaidTrack.setOrderNo(orderNo);
                    userPaidTrack.setUserId(userId);
                    userPaidTrack.setTrackId(trackId);
                    userPaidTrack.setAlbumId(trackInfo.getAlbumId());
                    if (this.paidTrackMapper.insert(userPaidTrack) == 1) {
                        // TODO: 发送消息给专辑服务，给声音累加购买量
                    }
                });

                break;
            case SystemConstant.ORDER_ITEM_TYPE_VIP:
                if (this.vipServiceMapper.selectOne(new LambdaQueryWrapper<UserVipService>().eq(UserVipService::getOrderNo, orderNo)) != null) {
                    return;
                }

                // 根据用户id查询用户
                UserInfo userInfo = this.userInfoMapper.selectById(userId);

                // 查询购买的vip套餐信息
                VipServiceConfig vipServiceConfig = this.vipServiceConfigMapper.selectById(itemIdList.get(0));
                Integer serviceMonth = vipServiceConfig.getServiceMonth(); // vip套餐的月数

                // 记录vip购买明细
                UserVipService userVipService = new UserVipService();
                userVipService.setUserId(userId);
                userVipService.setOrderNo(orderNo);
                // 判断当前是否是vip，默认起始时间就是今天
                Date startTime = new Date();
                Date expireTime = userInfo.getVipExpireTime(); // 现有vip过期时间
                // 如果是未过期vip，应该是过期时间+1天
                if (userInfo.getIsVip().equals(1) && expireTime != null && expireTime.after(new Date())){
                    startTime = LocalDateTime.fromDateFields(expireTime).plusDays(1).toDate();
                }
                // vip套餐的截止时间
                expireTime = LocalDateTime.fromDateFields(startTime).plusMonths(serviceMonth).toDate();
                userVipService.setStartTime(startTime);
                userVipService.setExpireTime(expireTime);
                this.vipServiceMapper.insert(userVipService);

                // 更新vip状态和过期时间
                userInfo.setIsVip(1);
                userInfo.setVipExpireTime(expireTime);
                this.userInfoMapper.updateById(userInfo);
                break;
        }
    }

    public static void main(String[] args) {
        LocalDateTime localDateTime = LocalDateTime.fromDateFields(new Date());
        LocalDateTime dateTime = localDateTime.plusDays(1);
        System.out.println(dateTime.toDate());
    }
}