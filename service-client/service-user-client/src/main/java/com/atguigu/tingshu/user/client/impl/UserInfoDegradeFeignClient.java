package com.atguigu.tingshu.user.client.impl;


import com.atguigu.tingshu.common.result.Result;
import com.atguigu.tingshu.model.user.UserPaidTrack;
import com.atguigu.tingshu.user.client.UserInfoFeignClient;
import com.atguigu.tingshu.vo.user.UserInfoVo;
import org.springframework.stereotype.Component;

import java.util.Date;
import java.util.List;

@Component
public class UserInfoDegradeFeignClient implements UserInfoFeignClient {

    @Override
    public Result<UserInfoVo> getUserById(Long userId) {
        return null;
    }

    @Override
    public Result<Boolean> isPaidAlbum(Long albumId) {
        return null;
    }

    @Override
    public Result<List<UserPaidTrack>> getPaidTracks(Long albumId) {
        return null;
    }

    @Override
    public Result updateUserVipStatus(String expireTime) {
        return null;
    }
}
