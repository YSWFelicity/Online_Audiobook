package com.atguigu.tingshu.album.client.impl;


import com.atguigu.tingshu.album.client.AlbumInfoFeignClient;
import com.atguigu.tingshu.common.result.Result;
import com.atguigu.tingshu.model.album.AlbumAttributeValue;
import com.atguigu.tingshu.model.album.AlbumInfo;
import com.atguigu.tingshu.model.album.BaseCategoryView;
import com.atguigu.tingshu.vo.album.AlbumStatVo;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class AlbumInfoDegradeFeignClient implements AlbumInfoFeignClient {


    @Override
    public Result<List<AlbumInfo>> findAlbumPage(Integer page, Integer limit) {
        return null;
    }

    @Override
    public Result<AlbumStatVo> getAlbumStates(Long albumId) {
        return null;
    }

    @Override
    public Result<List<AlbumAttributeValue>> getAlbumAttributeValue(Long albumId) {
        return null;
    }

    @Override
    public Result<AlbumInfo> getAlbumInfo(Long albumId) {
        return null;
    }

    @Override
    public Result<List<Long>> getChangedStats(String startTime, String endTime) {
        return null;
    }

    @Override
    public Result<List<AlbumStatVo>> getAlbumStateByAlbumIds(List<Long> albumIds) {
        return null;
    }
}
