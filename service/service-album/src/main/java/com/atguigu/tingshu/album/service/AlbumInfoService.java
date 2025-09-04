package com.atguigu.tingshu.album.service;

import com.atguigu.tingshu.model.album.AlbumAttributeValue;
import com.atguigu.tingshu.model.album.AlbumInfo;
import com.atguigu.tingshu.query.album.AlbumInfoQuery;
import com.atguigu.tingshu.vo.album.AlbumInfoVo;
import com.atguigu.tingshu.vo.album.AlbumListVo;
import com.atguigu.tingshu.vo.album.AlbumStatVo;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;

import java.io.FileNotFoundException;
import java.util.List;

public interface AlbumInfoService extends IService<AlbumInfo> {


    void saveAlbumInfo(AlbumInfoVo albumInfoVo);

    Page<AlbumListVo> findUserAlbumPage(Integer page, Integer limit, AlbumInfoQuery query);

    AlbumInfo getAlbumInfo(Long albumId);

    void updateAlbumInfo(Long albumId, AlbumInfoVo albumInfoVo) throws FileNotFoundException;

    void removeAlbumInfo(Long albumId);

    List<AlbumInfo> findUserAllAlbumList();

    AlbumStatVo getAlbumStates(Long albumId);

    List<AlbumAttributeValue> getAlbumAttributeValue(Long albumId);

    void testLock();

    void testRead();

    void testWrite();

    void testLatch();

    void testCountDown();

    List<Long> getChangedStats(String startTime, String endTime);

    List<AlbumStatVo> getAlbumStateByAlbumIds(List<Long> albumIds);
}
