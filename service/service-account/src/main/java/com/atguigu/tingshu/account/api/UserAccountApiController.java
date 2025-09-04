package com.atguigu.tingshu.account.api;

import com.atguigu.tingshu.account.service.UserAccountService;
import com.atguigu.tingshu.common.login.GuiGuLogin;
import com.atguigu.tingshu.common.result.Result;
import com.atguigu.tingshu.common.util.AuthContextHolder;
import com.atguigu.tingshu.model.account.UserAccount;
import com.atguigu.tingshu.vo.account.AccountLockResultVo;
import com.atguigu.tingshu.vo.account.AccountLockVo;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;


import com.atguigu.tingshu.account.service.UserAccountService;
import com.atguigu.tingshu.common.constant.SystemConstant;
import com.atguigu.tingshu.common.login.GuiGuLogin;
import com.atguigu.tingshu.common.result.Result;
import com.atguigu.tingshu.common.util.AuthContextHolder;
import com.atguigu.tingshu.model.account.UserAccount;
import com.atguigu.tingshu.model.account.UserAccountDetail;
import com.atguigu.tingshu.vo.account.AccountLockResultVo;
import com.atguigu.tingshu.vo.account.AccountLockVo;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;

@Tag(name = "用户账户管理")
@RestController
@RequestMapping("api/account/userAccount")
@SuppressWarnings({"unchecked", "rawtypes"})
public class UserAccountApiController {

	@Autowired
	private UserAccountService userAccountService;

	@PostMapping("initAccount/{userId}")
	public Result initAccount(@PathVariable Long userId){

		this.userAccountService.saveAccount(userId);
		return Result.ok();
	}

	@GuiGuLogin(required = false)
	@GetMapping("getAvailableAmount")
	public Result<BigDecimal> getAvailableAmount(){
		Long userId = AuthContextHolder.getUserId();
		if (userId == null){
			return Result.ok(new BigDecimal(0));
		}
		UserAccount userAccount = this.userAccountService.getOne(new LambdaQueryWrapper<UserAccount>().eq(UserAccount::getUserId, userId));
		if (userAccount == null) {
			return Result.ok(new BigDecimal(0));
		}
		return Result.ok(userAccount.getAvailableAmount());
	}

	@GuiGuLogin
	@PostMapping("check/lock")
	public Result<AccountLockResultVo> checkLock(@RequestBody AccountLockVo accountLockVo){
		AccountLockResultVo resultVo = this.userAccountService.checkLock(accountLockVo);
		return Result.ok(resultVo);
	}

	@GuiGuLogin
	@GetMapping("findUserRechargePage/{page}/{limit}")
	public Result<Page<UserAccountDetail>> findUserRechargePage(@PathVariable Integer page, @PathVariable Integer limit){
		Page<UserAccountDetail> userAccountDetails = this.userAccountService.findUserAccountPage(SystemConstant.ACCOUNT_TRADE_TYPE_DEPOSIT, page, limit);
		return Result.ok(userAccountDetails);
	}

	@GuiGuLogin
	@GetMapping("findUserConsumePage/{page}/{limit}")
	public Result<Page<UserAccountDetail>> findUserConsumePage(@PathVariable Integer page, @PathVariable Integer limit){
		Page<UserAccountDetail> userAccountDetails = this.userAccountService.findUserAccountPage(SystemConstant.ACCOUNT_TRADE_TYPE_MINUS, page, limit);
		return Result.ok(userAccountDetails);
	}
}

