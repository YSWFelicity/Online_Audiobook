package com.atguigu.tingshu.user.service;

import com.atguigu.tingshu.model.user.UserInfo;
import com.atguigu.tingshu.model.user.UserPaidTrack;
import com.baomidou.mybatisplus.extension.service.IService;

import java.util.List;
import java.util.Map;

public interface UserInfoService extends IService<UserInfo> {
    Boolean isPaidAlbum(Long userId, Long albumId);

    List<UserPaidTrack> getPaidTracks(Long userId, Long albumId);

    void updateUserVipStatus(String expireTime);

    // Map<String, Object> login(String code);
}
