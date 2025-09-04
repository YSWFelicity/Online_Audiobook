package com.atguigu.tingshu.album.client;

import com.atguigu.tingshu.album.client.impl.AlbumInfoDegradeFeignClient;
import com.atguigu.tingshu.common.result.Result;
import com.atguigu.tingshu.model.album.AlbumAttributeValue;
import com.atguigu.tingshu.model.album.AlbumInfo;
import com.atguigu.tingshu.vo.album.AlbumStatVo;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import java.util.List;

/**
 * <p>
 * 产品列表API接口
 * </p>
 *
 * @author qy
 */
@FeignClient(value = "service-album", fallback = AlbumInfoDegradeFeignClient.class)
public interface AlbumInfoFeignClient {

    @PostMapping("api/album/albumInfo/findAlbumPage/{page}/{limit}")
    Result<List<AlbumInfo>> findAlbumPage(
            @PathVariable("page")Integer page,
            @PathVariable("limit")Integer limit
    );

    @GetMapping("api/album/albumInfo/getAlbumStates/{albumId}")
    Result<AlbumStatVo> getAlbumStates(@PathVariable Long albumId);

    @GetMapping("api/album/albumInfo/getAlbumAttributeValue/{albumId}")
    Result<List<AlbumAttributeValue>> getAlbumAttributeValue(@PathVariable Long albumId);

    @GetMapping("api/album/albumInfo/getAlbumInfo/{albumId}")
    Result<AlbumInfo> getAlbumInfo(@PathVariable("albumId")Long albumId);

    @GetMapping("api/album/albumInfo/getChangedStats/{startTime}/{endTime}")
    Result<List<Long>> getChangedStats(@PathVariable("startTime")String startTime, @PathVariable("endTime")String endTime);

    @PostMapping("api/album/albumInfo/getAlbumStateByAlbumIds")
    Result<List<AlbumStatVo>> getAlbumStateByAlbumIds(@RequestBody List<Long> albumIds);
}