package com.atguigu.tingshu.album.service.impl;

import com.atguigu.tingshu.album.mapper.AlbumAttributeValueMapper;
import com.atguigu.tingshu.album.mapper.AlbumInfoMapper;
import com.atguigu.tingshu.album.mapper.AlbumStatMapper;
import com.atguigu.tingshu.album.service.AlbumInfoService;
import com.atguigu.tingshu.album.service.AlbumStatService;
import com.atguigu.tingshu.common.constant.SystemConstant;
import com.atguigu.tingshu.common.util.AuthContextHolder;
import com.atguigu.tingshu.model.album.AlbumAttributeValue;
import com.atguigu.tingshu.model.album.AlbumInfo;
import com.atguigu.tingshu.model.album.AlbumStat;
import com.atguigu.tingshu.query.album.AlbumInfoQuery;
import com.atguigu.tingshu.vo.album.AlbumAttributeValueVo;
import com.atguigu.tingshu.vo.album.AlbumInfoVo;
import com.atguigu.tingshu.vo.album.AlbumListVo;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

import java.util.List;

@Slf4j
@Service
@SuppressWarnings({"unchecked", "rawtypes"})
public class AlbumStatServiceImpl extends ServiceImpl<AlbumStatMapper, AlbumStat> implements AlbumStatService {

	@Autowired
	private AlbumStatMapper albumStatMapper;

	@Transactional
	public void saveAlbumStat(Long albumInfoId) {
		initAlbumStat(albumInfoId, SystemConstant.ALBUM_STAT_PLAY);
		initAlbumStat(albumInfoId, SystemConstant.ALBUM_STAT_SUBSCRIBE);
		initAlbumStat(albumInfoId, SystemConstant.ALBUM_STAT_BUY);
		initAlbumStat(albumInfoId, SystemConstant.ALBUM_STAT_COMMENT);
	}

	private void initAlbumStat(Long albumInfoId, String type) {
		AlbumStat albumStat = new AlbumStat();
		albumStat.setAlbumId(albumInfoId);
		albumStat.setStatType(type);
		albumStat.setStatNum(0);
		this.albumStatMapper.insert(albumStat);
	}
}