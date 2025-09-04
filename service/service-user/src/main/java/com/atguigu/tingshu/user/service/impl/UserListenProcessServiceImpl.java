package com.atguigu.tingshu.user.service.impl;

import com.alibaba.fastjson.JSON;
import com.atguigu.tingshu.common.constant.KafkaConstant;
import com.atguigu.tingshu.common.constant.RedisConstant;
import com.atguigu.tingshu.common.constant.SystemConstant;
import com.atguigu.tingshu.common.execption.GuiguException;
import com.atguigu.tingshu.common.result.ResultCodeEnum;
import com.atguigu.tingshu.common.service.KafkaService;
import com.atguigu.tingshu.common.util.AuthContextHolder;
import com.atguigu.tingshu.common.util.MongoUtil;
import com.atguigu.tingshu.model.user.UserListenProcess;
import com.atguigu.tingshu.user.service.UserListenProcessService;
import com.atguigu.tingshu.vo.album.TrackStatMqVo;
import com.atguigu.tingshu.vo.user.UserListenProcessVo;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import org.joda.time.DateTime;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

@Service
@SuppressWarnings({"unchecked", "rawtypes"})
public class UserListenProcessServiceImpl implements UserListenProcessService {

	@Autowired
	private MongoTemplate mongoTemplate;

	@Autowired
	private RedisTemplate redisTemplate;

	@Autowired
	private KafkaService kafkaService;

	@Override
	public BigDecimal getTrackBreakSecond(Long trackId) {

		// 获取用户id
		Long userId = AuthContextHolder.getUserId();
		if (userId == null){
			return new BigDecimal(0);
		}

		// 通过工具类获取当前用户的播放进度所在的集合
		String collectionName = MongoUtil.getCollectionName(MongoUtil.MongoCollectionEnum.USER_LISTEN_PROCESS, userId);
		// 查询播放进度
		UserListenProcess userListenProcess = this.mongoTemplate.findOne(Query.query(Criteria.where("userId").is(userId)
				.and("trackId").is(trackId)), UserListenProcess.class, collectionName);
		// 判断播放进度是否为空
		if (userListenProcess == null) {
			return new BigDecimal(0);
		}

		return userListenProcess.getBreakSecond();
	}

	@Override
	public void updateListenProcess(UserListenProcessVo userListenProcessVo) {
		// 获取用户id
		Long userId = AuthContextHolder.getUserId();
		if (userId == null){
			return ;
		}

		Long trackId = userListenProcessVo.getTrackId();

		// 通过工具类获取当前用户的播放进度所在的集合
		String collectionName = MongoUtil.getCollectionName(MongoUtil.MongoCollectionEnum.USER_LISTEN_PROCESS, userId);
		// 查询播放进度
		UserListenProcess userListenProcess = this.mongoTemplate.findOne(Query.query(Criteria.where("userId").is(userId)
				.and("trackId").is(userListenProcessVo.getTrackId())), UserListenProcess.class, collectionName);
		// 判断播放进度是否为空
		if (userListenProcess == null) {
			// 新增播放进度
			userListenProcess = new UserListenProcess();
			BeanUtils.copyProperties(userListenProcessVo, userListenProcess);
			userListenProcess.setId(userId + "-" + trackId);
			userListenProcess.setUserId(userId);
			userListenProcess.setIsShow(1);
			userListenProcess.setCreateTime(new Date());
			userListenProcess.setUpdateTime(userListenProcess.getCreateTime());
		} else {
			// 更新播放进度
			userListenProcess.setUpdateTime(new Date());
			userListenProcess.setBreakSecond(userListenProcessVo.getBreakSecond());
		}
		// 保存播放进度，如果存在则覆盖更新，否则就是新增
		this.mongoTemplate.save(userListenProcess, collectionName);

		// 四个一
		Boolean flag = this.redisTemplate.opsForValue().getBit(RedisConstant.USER_LISTEN_PROCESS_PREFIX + userId, trackId);
		if (flag){
			// 如果已统计则直接结束。
			return;
		}
		// 设置为已统计
		this.redisTemplate.opsForValue().setBit(RedisConstant.USER_LISTEN_PROCESS_PREFIX + userId, trackId, true);
		// 第二天凌晨过期：获取第二天凌晨的时间 - 系统当前时间
		LocalDateTime endTime = LocalDateTime.of(LocalDate.now().plusDays(1), LocalTime.MIN);
		LocalDateTime starTime = LocalDateTime.now();
		long expire = ChronoUnit.SECONDS.between(starTime, endTime);
		this.redisTemplate.expire(RedisConstant.USER_LISTEN_PROCESS_PREFIX + userId, expire, TimeUnit.SECONDS);

		// 发送消息给kafka
		TrackStatMqVo statMqVo = new TrackStatMqVo();
		statMqVo.setBusinessNo(IdWorker.getIdStr());
		statMqVo.setAlbumId(userListenProcessVo.getAlbumId());
		statMqVo.setTarckId(trackId);
		statMqVo.setStatType(SystemConstant.TRACK_STAT_PLAY);
		statMqVo.setCount(1);
		this.kafkaService.sendMsg(KafkaConstant.QUEUE_TRACK_STAT_UPDATE, JSON.toJSONString(statMqVo));
	}

	@Override
	public Map<String, Object> getLatelyTrack() {

		// 获取登录用户id
		Long userId = AuthContextHolder.getUserId();
		if (userId == null){
			// 到mysql查询推广的声音
			throw new GuiguException(ResultCodeEnum.ILLEGAL_REQUEST);
		}

		// 通过工具类获取当前用户的播放进度在那个集合中
		String collectionName = MongoUtil.getCollectionName(MongoUtil.MongoCollectionEnum.USER_LISTEN_PROCESS, userId);
		// 查询历史播放进度：根据更新时间降序排列sort，只获取第一条limit(1)
		UserListenProcess userListenProcess = this.mongoTemplate
				.findOne(Query.query(Criteria.where("userId").is(userId))
						.with(Sort.by(Sort.Order.desc("updateTime"))),
				UserListenProcess.class, collectionName);
		// 判断播放进度是否为空
		if (userListenProcess == null) {
			// 到mysql查询推广的声音
			throw new GuiguException(ResultCodeEnum.ILLEGAL_REQUEST);
		}

		Map<String, Object> map = new HashMap<>();
		map.put("albumId", userListenProcess.getAlbumId());
		map.put("trackId", userListenProcess.getTrackId());
		return map;
	}

	public static void main(String[] args) {
		LocalDateTime endTime = LocalDateTime.of(LocalDate.now().plusDays(1), LocalTime.MIN);
		System.out.println(endTime);
		LocalDateTime starTime = LocalDateTime.now();
		System.out.println(ChronoUnit.SECONDS.between(starTime, endTime));
	}
}
