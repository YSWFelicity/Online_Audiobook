package com.atguigu.tingshu.user.client;

import com.atguigu.tingshu.common.result.Result;
import com.atguigu.tingshu.model.user.UserPaidTrack;
import com.atguigu.tingshu.user.client.impl.UserInfoDegradeFeignClient;
import com.atguigu.tingshu.vo.user.UserInfoVo;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;

import java.util.Date;
import java.util.List;

/**
 * <p>
 * 产品列表API接口
 * </p>
 *
 * @author qy
 */
@FeignClient(value = "service-user", fallback = UserInfoDegradeFeignClient.class)
public interface UserInfoFeignClient {

    @GetMapping("api/user/userInfo/getUserById/{userId}")
    Result<UserInfoVo> getUserById(@PathVariable Long userId);

    @GetMapping("api/user/userInfo/isPaidAlbum/{albumId}")
    Result<Boolean> isPaidAlbum(@PathVariable Long albumId);

    @GetMapping("api/user/userInfo/getPaidTracks/{albumId}")
    Result<List<UserPaidTrack>> getPaidTracks(@PathVariable Long albumId);

    @PutMapping("api/user/userInfo/updateUserVipStatus/{expireTime}")
    Result updateUserVipStatus(@PathVariable String expireTime);
}