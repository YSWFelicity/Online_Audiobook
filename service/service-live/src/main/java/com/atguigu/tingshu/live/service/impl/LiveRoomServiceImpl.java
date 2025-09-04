package com.atguigu.tingshu.live.service.impl;

import com.atguigu.tingshu.common.util.AuthContextHolder;
import com.atguigu.tingshu.live.config.LiveProperties;
import com.atguigu.tingshu.live.mapper.LiveRoomMapper;
import com.atguigu.tingshu.live.service.LiveRoomService;
import com.atguigu.tingshu.model.live.LiveRoom;
import com.atguigu.tingshu.vo.live.LiveRoomVo;
import com.atguigu.tingshu.vo.live.TencentLiveAddressVo;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Service;

import java.util.Date;

@EnableConfigurationProperties(LiveProperties.class)
@Service
@SuppressWarnings({"unchecked", "rawtypes"})
public class LiveRoomServiceImpl extends ServiceImpl<LiveRoomMapper, LiveRoom> implements LiveRoomService {

	@Autowired
	private LiveRoomMapper liveRoomMapper;

	@Autowired
	private LiveProperties liveProperties;

	@Override
	public LiveRoom saveLiveRoom(LiveRoomVo liveRoomVo) {
		// 验证是否存在未过期的直播间，如果存在则直接返回
		Long userId = AuthContextHolder.getUserId();
		LiveRoom liveRoom = this.getOne(new LambdaQueryWrapper<LiveRoom>()
				.eq(LiveRoom::getUserId, userId)
				.gt(LiveRoom::getExpireTime, new Date()));
		if (liveRoom != null){
			return liveRoom;
		}

		// 如果不存在未过期的直播间则新增
		liveRoom = new LiveRoom();
		BeanUtils.copyProperties(liveRoomVo, liveRoom);
		liveRoom.setUserId(userId);
		liveRoom.setStatus("1");
		liveRoom.setAppName(this.liveProperties.getAppName());
		String streamName = "guigu" + IdWorker.getIdStr();
		liveRoom.setStreamName(streamName);
		// 生成推拉流地址
		TencentLiveAddressVo liveAddress =
				this.liveProperties.getLiveAddress(streamName, liveRoomVo.getExpireTime()
						.getTime()/1000);
		liveRoom.setPushUrl(liveAddress.getPushWebRtcUrl());
		liveRoom.setPlayUrl(liveAddress.getPullWebRtcUrl());
		this.save(liveRoom);

		return liveRoom;
	}
}
