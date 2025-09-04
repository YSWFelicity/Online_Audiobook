package com.atguigu.tingshu.user.api;

import com.atguigu.tingshu.common.login.GuiGuLogin;
import com.atguigu.tingshu.common.result.Result;
import com.atguigu.tingshu.user.service.UserListenProcessService;
import com.atguigu.tingshu.vo.user.UserListenProcessVo;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Objects;

@Tag(name = "用户声音播放进度管理接口")
@RestController
@RequestMapping("api/user/userListenProcess")
@SuppressWarnings({"unchecked", "rawtypes"})
public class UserListenProcessApiController {

	@Autowired
	private UserListenProcessService userListenProcessService;

	@GuiGuLogin(required = false)
	@GetMapping("getTrackBreakSecond/{trackId}")
	public Result<BigDecimal> getTrackBreakSecond(@PathVariable Long trackId){
		BigDecimal process = this.userListenProcessService.getTrackBreakSecond(trackId);
		return Result.ok(process);
	}

	@GuiGuLogin(required = false)
	@PostMapping("updateListenProcess")
	public Result updateListenProcess(@RequestBody UserListenProcessVo userListenProcessVo){
		this.userListenProcessService.updateListenProcess(userListenProcessVo);
		return Result.ok();
	}

	@GuiGuLogin
	@GetMapping("getLatelyTrack")
	public Result<Map<String, Object>> getLatelyTrack(){
		Map<String, Object> map = this.userListenProcessService.getLatelyTrack();
		return Result.ok(map);
	}

}

