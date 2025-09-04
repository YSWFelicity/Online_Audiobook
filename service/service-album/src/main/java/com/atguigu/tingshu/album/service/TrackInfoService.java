package com.atguigu.tingshu.album.service;

import com.atguigu.tingshu.model.album.TrackInfo;
import com.atguigu.tingshu.query.album.TrackInfoQuery;
import com.atguigu.tingshu.vo.album.*;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface TrackInfoService extends IService<TrackInfo> {


    void saveTrackInfo(TrackInfoVo trackInfoVo);

    Page<TrackListVo> findUserTrackPage(Integer page, Integer limit, TrackInfoQuery query);

    void updateTrackInfo(Long trackId, TrackInfoVo trackInfoVo);

    void removeTrackInfo(Long trackId);

    Page<AlbumTrackListVo> findAlbumTrackPage(Long albumId, Integer page, Integer limit);

    TrackStatVo getTrackStatVo(Long trackId);

    List<TrackOrderVo> findUserTrackPaidList(Long trackId);

    List<TrackInfo> getBuyTracks(Long trackId, Integer count);
}
