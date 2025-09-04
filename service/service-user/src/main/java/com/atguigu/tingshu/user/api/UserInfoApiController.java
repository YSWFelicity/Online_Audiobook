package com.atguigu.tingshu.user.api;

import com.atguigu.tingshu.common.login.GuiGuLogin;
import com.atguigu.tingshu.common.result.Result;
import com.atguigu.tingshu.common.util.AuthContextHolder;
import com.atguigu.tingshu.model.user.UserInfo;
import com.atguigu.tingshu.model.user.UserPaidTrack;
import com.atguigu.tingshu.user.service.UserInfoService;
import com.atguigu.tingshu.vo.user.UserInfoVo;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.Date;
import java.util.List;

@Tag(name = "用户管理接口")
@RestController
@RequestMapping("api/user/userInfo")
@SuppressWarnings({"unchecked", "rawtypes"})
public class UserInfoApiController {

	@Autowired
	private UserInfoService userInfoService;

	@GetMapping("getUserById/{userId}")
	public Result<UserInfoVo> getUserById(@PathVariable Long userId){
		try {
			Thread.sleep(20);
		} catch (InterruptedException e) {
			throw new RuntimeException(e);
		}
		UserInfo userInfo = this.userInfoService.getById(userId);
		UserInfoVo userInfoVo = new UserInfoVo();
		BeanUtils.copyProperties(userInfo, userInfoVo);
		return Result.ok(userInfoVo);
	}

	@GuiGuLogin
	@GetMapping("isPaidAlbum/{albumId}")
	public Result<Boolean> isPaidAlbum(@PathVariable Long albumId){
		Long userId = AuthContextHolder.getUserId();
		Boolean flag = this.userInfoService.isPaidAlbum(userId, albumId);
		return Result.ok(flag);
	}

	@GuiGuLogin
	@GetMapping("getPaidTracks/{albumId}")
	public Result<List<UserPaidTrack>> getPaidTracks(@PathVariable Long albumId){
		Long userId = AuthContextHolder.getUserId();
		List<UserPaidTrack> userPaidTracks = this.userInfoService.getPaidTracks(userId, albumId);
		return Result.ok(userPaidTracks);
	}

	@PutMapping("updateUserVipStatus/{expireTime}")
	public Result updateUserVipStatus(@PathVariable String expireTime){
		this.userInfoService.updateUserVipStatus(expireTime);
		return Result.ok();
	}
}



