package com.atguigu.tingshu.album.service.impl;

import com.atguigu.tingshu.album.mapper.AlbumInfoMapper;
import com.atguigu.tingshu.album.mapper.TrackInfoMapper;
import com.atguigu.tingshu.album.mapper.TrackStatMapper;
import com.atguigu.tingshu.album.service.TrackInfoService;
import com.atguigu.tingshu.album.service.VodService;
import com.atguigu.tingshu.common.constant.SystemConstant;
import com.atguigu.tingshu.common.execption.GuiguException;
import com.atguigu.tingshu.common.result.Result;
import com.atguigu.tingshu.common.result.ResultCodeEnum;
import com.atguigu.tingshu.common.util.AuthContextHolder;
import com.atguigu.tingshu.model.album.AlbumInfo;
import com.atguigu.tingshu.model.album.TrackInfo;
import com.atguigu.tingshu.model.album.TrackStat;
import com.atguigu.tingshu.model.user.UserPaidTrack;
import com.atguigu.tingshu.query.album.TrackInfoQuery;
import com.atguigu.tingshu.user.client.UserInfoFeignClient;
import com.atguigu.tingshu.vo.album.*;
import com.atguigu.tingshu.vo.user.UserInfoVo;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.qcloud.vod.VodUploadClient;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.Assert;
import org.springframework.util.CollectionUtils;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.stream.Collectors;

@Slf4j
@Service
@SuppressWarnings({"unchecked", "rawtypes"})
public class TrackInfoServiceImpl extends ServiceImpl<TrackInfoMapper, TrackInfo> implements TrackInfoService {

	@Autowired
	private TrackInfoMapper trackInfoMapper;

	@Autowired
	private VodService vodService;

	@Autowired
	private AlbumInfoMapper albumInfoMapper;

	@Autowired
	private TrackStatMapper statMapper;

	@Resource
	private UserInfoFeignClient userInfoFeignClient;

	@Transactional
	@Override
	public void saveTrackInfo(TrackInfoVo trackInfoVo) {
		// 保存声音信息：track_info
		TrackInfo trackInfo = new TrackInfo();
		BeanUtils.copyProperties(trackInfoVo, trackInfo);
		// 获取用户id并设置
		Long userId = AuthContextHolder.getUserId();
		trackInfo.setUserId(userId == null ? 1 : userId);
		// 先查询同一个专辑下的最大的序列号
		TrackInfo preTrack = this.getOne(new LambdaQueryWrapper<TrackInfo>()
				.eq(TrackInfo::getAlbumId, trackInfoVo.getAlbumId())
				.orderByDesc(TrackInfo::getOrderNum)
				.last("limit 1").select(TrackInfo::getOrderNum));
		int orderNum = preTrack == null ? 1 : preTrack.getOrderNum() + 1;
		trackInfo.setOrderNum(orderNum);
		// 调用腾讯云接口获取媒体信息
		TrackMediaInfoVo trackMediaInfo = this.vodService.getTrackMediaInfo(trackInfoVo.getMediaFileId());
		if (trackMediaInfo != null) {
			trackInfo.setMediaSize(trackMediaInfo.getSize());
			trackInfo.setMediaUrl(trackMediaInfo.getMediaUrl());
			trackInfo.setMediaType(trackMediaInfo.getType());
			trackInfo.setMediaDuration(new BigDecimal(trackMediaInfo.getDuration()));
		}
		// 设置来源
		trackInfo.setSource(SystemConstant.TRACK_SOURCE_USER);
		trackInfo.setStatus(SystemConstant.TRACK_STATUS_PASS);
		this.save(trackInfo);
		Long trackId = trackInfo.getId();

		// 更新专辑中的包含声音数
		AlbumInfo albumInfo = this.albumInfoMapper.selectById(trackInfoVo.getAlbumId());
		albumInfo.setIncludeTrackCount(albumInfo.getIncludeTrackCount() + 1);
		this.albumInfoMapper.updateById(albumInfo);

		// 初始化统计信息：track_stat
		this.initTrackStat(trackId, SystemConstant.TRACK_STAT_PLAY);
		this.initTrackStat(trackId, SystemConstant.TRACK_STAT_COLLECT);
		this.initTrackStat(trackId, SystemConstant.TRACK_STAT_PRAISE);
		this.initTrackStat(trackId, SystemConstant.TRACK_STAT_COMMENT);
	}

	@Override
	public Page<TrackListVo> findUserTrackPage(Integer page, Integer limit, TrackInfoQuery query) {
		// 设置当前用户的id
		Long userId = AuthContextHolder.getUserId();
		query.setUserId(userId == null ? 1 : userId);
		return this.trackInfoMapper.findUserTrackPage(new Page<TrackListVo>(page, limit), query);
	}

	@Transactional
	@Override
	public void updateTrackInfo(Long trackId, TrackInfoVo trackInfoVo) {
		// 更新声音
		TrackInfo trackInfo = new TrackInfo();
		BeanUtils.copyProperties(trackInfoVo, trackInfo);
		trackInfo.setId(trackId);

		// 重新从腾讯云获取媒体信息，因为用户可能重新上传了一个新的声音
		TrackMediaInfoVo mediaInfo = this.vodService.getTrackMediaInfo(trackInfoVo.getMediaFileId());
		trackInfo.setMediaDuration(new BigDecimal(mediaInfo.getDuration()));
		trackInfo.setMediaSize(mediaInfo.getSize());
		trackInfo.setMediaUrl(mediaInfo.getMediaUrl());
		trackInfo.setMediaType(mediaInfo.getType());
		this.updateById(trackInfo);
	}

	@Transactional
	@Override
	public void removeTrackInfo(Long trackId) {
		// 先查询声音，获取专辑id 和 fileId
		TrackInfo trackInfo = this.getById(trackId);
		if (trackInfo == null) {
			return;
		}

		// 删除声音
		this.removeById(trackId);

		// 删除统计信息
		this.statMapper.delete(new LambdaUpdateWrapper<TrackStat>().eq(TrackStat::getTrackId, trackId));

		// 更新专辑中包含声音数
		AlbumInfo albumInfo = this.albumInfoMapper.selectById(trackInfo.getAlbumId());
		albumInfo.setIncludeTrackCount(albumInfo.getIncludeTrackCount() - 1);
		this.albumInfoMapper.updateById(albumInfo);

		// 删除腾讯云中的媒体
		this.vodService.deleteTrackInfo(trackInfo.getMediaFileId());
	}

	@Override
	public Page<AlbumTrackListVo> findAlbumTrackPage(Long albumId, Integer page, Integer limit) {

		// 1.根据专辑id分页查询声音列表
		Page<AlbumTrackListVo> trackListVoPage = this.trackInfoMapper
				.findAlbumTrackPage(new Page<>(page, limit), albumId);
		List<AlbumTrackListVo> albumTrackListVos = null;
		if (trackListVoPage == null || CollectionUtils
				.isEmpty(albumTrackListVos = trackListVoPage.getRecords())){
			throw new GuiguException(ResultCodeEnum.ILLEGAL_REQUEST);
		}

		// 2.根据专辑id查询专辑
		AlbumInfo albumInfo = this.albumInfoMapper.selectById(albumId);
		if (albumInfo == null){
			throw new GuiguException(ResultCodeEnum.ILLEGAL_REQUEST);
		}

		// 3.判断专辑的付费类型
		if (SystemConstant.ALBUM_PAY_TYPE_FREE.equals(albumInfo.getPayType())) {
			return trackListVoPage;
		}

		// 4.获取需要付费的声音列表
		Integer freeCount = albumInfo.getTracksForFree();
		List<AlbumTrackListVo> needPaidTracks = albumTrackListVos.stream()
				.filter(albumTrackListVo -> albumTrackListVo.getOrderNum() > freeCount)
				.collect(Collectors.toList());
		// 5.判断当前页中需要付费的声音列表是否为空，为空则说明都是免费试听的
		if (CollectionUtils.isEmpty(needPaidTracks)){
			return trackListVoPage;
		}

		// 6.获取当前用户的id
		Long userId = AuthContextHolder.getUserId();
		// 7.判断当前用户是否未登录，如果未登录则该显示收费就显示收费
		if (userId == null){
			needPaidTracks.forEach(track -> track.setIsShowPaidMark(true));
			return trackListVoPage;
		}

		// 8.根据用户id查询用户
		Result<UserInfoVo> userInfoVoResult = this.userInfoFeignClient.getUserById(userId);
		Assert.notNull(userInfoVoResult, "分页查询声音列表时，获取用户信息失败！");
		UserInfoVo userInfoVo = userInfoVoResult.getData();
		Assert.notNull(userInfoVo, "分页查询声音列表时，获取用户信息失败！");
		// 9.判断是否是未过期vip并且是vip免费专辑，如果是则不需要作付费处理
		if (userInfoVo.getIsVip() == 1 && userInfoVo.getVipExpireTime().after(new Date())
				&& SystemConstant.ALBUM_PAY_TYPE_VIPFREE.equals(albumInfo.getPayType())){
			return trackListVoPage;
		}

		// 10.查询是否购买过该专辑
		Result<Boolean> paidAlbumResult = this.userInfoFeignClient.isPaidAlbum(albumId);
		Assert.notNull(paidAlbumResult, "分页查询声音列表时，获取已购买专辑失败！");
		Boolean paidAlbum = paidAlbumResult.getData();
		// 11.判断是否已购买，如果已购买，不需要作付费处理
		if (paidAlbum != null && paidAlbum){
			return trackListVoPage;
		}

		// 12.查询用户购买该专辑的声音列表
		Result<List<UserPaidTrack>> paidTracksResult = this.userInfoFeignClient.getPaidTracks(albumId);
		Assert.notNull(paidTracksResult, "分页查询声音列表时，获取已购买的声音列表失败！");
		List<UserPaidTrack> userPaidTracks = paidTracksResult.getData();
		if (CollectionUtils.isEmpty(userPaidTracks)){
			needPaidTracks.forEach(track -> track.setIsShowPaidMark(true));
		} else {
			// 获取已购买的声音id集合
			List<Long> paidTrackIds = userPaidTracks.stream()
					.map(UserPaidTrack::getTrackId).collect(Collectors.toList());
			// 判断每一个声音是否在已购买的声音列表中
			needPaidTracks.forEach(track -> {
				if (!paidTrackIds.contains(track.getTrackId())){
					track.setIsShowPaidMark(true);
				}
			});
		}

		return trackListVoPage;
	}

	@Override
	public TrackStatVo getTrackStatVo(Long trackId) {

		return this.trackInfoMapper.getTrackStatVo(trackId);
	}

	@Override
	public List<TrackOrderVo> findUserTrackPaidList(Long trackId) {

		// 根据声音id查询声音
		TrackInfo trackInfo = this.getById(trackId);
		if (trackInfo == null) {
			throw new GuiguException(ResultCodeEnum.ILLEGAL_REQUEST);
		}

		// 根据专辑id查询同一专辑下本集及以后的需要购买的声音列表
		Long albumId = trackInfo.getAlbumId();
		List<TrackInfo> trackInfos = this.list(new LambdaQueryWrapper<TrackInfo>().eq(TrackInfo::getAlbumId, albumId)
				.ge(TrackInfo::getOrderNum, trackInfo.getOrderNum()));

		// 查询本专辑已购买的声音列表
		Result<List<UserPaidTrack>> paidTracksResult = this.userInfoFeignClient.getPaidTracks(albumId);
		Assert.notNull(paidTracksResult, "生成声音购买模式列表时，获取已购买声音列表失败！");
		List<UserPaidTrack> paidTracks = paidTracksResult.getData();
		// 获取需要购买的声音列表
		List<TrackInfo> needPaidTracks = trackInfos;
		if (!CollectionUtils.isEmpty(paidTracks)){
			// 获取已购买的声音id集合
			List<Long> paidTrackIds = paidTracks.stream().map(UserPaidTrack::getTrackId).collect(Collectors.toList());
			// 过滤掉已购买，获取未购买的声音列表
			needPaidTracks = trackInfos.stream().filter(track -> !paidTrackIds.contains(track.getId())).collect(Collectors.toList());
		}

		// 判断需要购买的声音列表是否为空，如果为空则直接结束
		if (CollectionUtils.isEmpty(needPaidTracks)){
			throw new GuiguException(ResultCodeEnum.ILLEGAL_REQUEST);
		}

		// 根据专辑id查询专辑
		AlbumInfo albumInfo = this.albumInfoMapper.selectById(albumId);
		Assert.notNull(albumInfo, "组装声音购买模式列表时，对应的专辑不存在！");
		BigDecimal price = albumInfo.getPrice();

		// 组装出购买模式列表
		List<TrackOrderVo> trackOrderVos = new ArrayList<>();
		int count = needPaidTracks.size();
		// 本集：必有，所以直接把本集放入购买列表
		TrackOrderVo trackOrderVo = new TrackOrderVo();
		trackOrderVos.add(trackOrderVo);
		trackOrderVo.setName("本集");
		trackOrderVo.setTrackCount(1);
		trackOrderVo.setPrice(price);

		// 后10集
		if (count > 10) {
			TrackOrderVo orderVo = new TrackOrderVo();
			trackOrderVos.add(orderVo);
			orderVo.setName("后10集");
			orderVo.setTrackCount(10);
			orderVo.setPrice(price.multiply(new BigDecimal(10)));
		}

		// 后20集
		if (count > 20) {
			TrackOrderVo orderVo = new TrackOrderVo();
			trackOrderVos.add(orderVo);
			orderVo.setName("后20集");
			orderVo.setTrackCount(20);
			orderVo.setPrice(price.multiply(new BigDecimal(20)));
		}

		// 后30集
		if (count > 30) {
			TrackOrderVo orderVo = new TrackOrderVo();
			trackOrderVos.add(orderVo);
			orderVo.setName("后30集");
			orderVo.setTrackCount(30);
			orderVo.setPrice(price.multiply(new BigDecimal(30)));
		}

		// 后50集
		if (count > 50) {
			TrackOrderVo orderVo = new TrackOrderVo();
			trackOrderVos.add(orderVo);
			orderVo.setName("后50集");
			orderVo.setTrackCount(50);
			orderVo.setPrice(price.multiply(new BigDecimal(50)));
		}

		// 后N集
		if (count > 1) {
			TrackOrderVo orderVo = new TrackOrderVo();
			trackOrderVos.add(orderVo);
			orderVo.setName("后" + count + "集");
			orderVo.setTrackCount(count);
			orderVo.setPrice(price.multiply(new BigDecimal(count)));
		}

		return trackOrderVos;
	}

	@Override
	public List<TrackInfo> getBuyTracks(Long trackId, Integer count) {

		// 根据声音的id查询声音
		TrackInfo trackInfo = this.getById(trackId);
		if (trackInfo == null){
			return null;
		}

		// 构建查询条件
		LambdaQueryWrapper<TrackInfo> wrapper = new LambdaQueryWrapper<TrackInfo>()
				.eq(TrackInfo::getAlbumId, trackInfo.getAlbumId())
				.ge(TrackInfo::getOrderNum, trackInfo.getOrderNum())
				.last("limit " + count)
				.select(TrackInfo::getId, TrackInfo::getTrackTitle, TrackInfo::getCoverUrl);

		// 根据用户id和专辑id查询已购买的声音列表
		Result<List<UserPaidTrack>> paidTracksResult = this.userInfoFeignClient.getPaidTracks(trackInfo.getAlbumId());
		Assert.notNull(paidTracksResult, "查询本次购买的声音列表时，获取已购买的声音失败！");
		List<UserPaidTrack> userPaidTracks = paidTracksResult.getData();
		if (!CollectionUtils.isEmpty(userPaidTracks)){
			List<Long> paidTrackIds = userPaidTracks.stream().map(UserPaidTrack::getTrackId).collect(Collectors.toList());
			wrapper.notIn(TrackInfo::getId, paidTrackIds); // 排除掉已购买的
		}

		// 查询同一专辑下本集及本集以后未购买的的声音列表（count）
		return this.list(wrapper);
	}



	private void initTrackStat(Long trackId, String type){
		TrackStat trackStat = new TrackStat();
		trackStat.setTrackId(trackId);
		trackStat.setStatType(type);
		trackStat.setStatNum(0);
		this.statMapper.insert(trackStat);
	}

}
