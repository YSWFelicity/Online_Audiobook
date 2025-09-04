package com.atguigu.tingshu.account.client;

import com.atguigu.tingshu.account.client.impl.UserAccountDegradeFeignClient;
import com.atguigu.tingshu.common.result.Result;
import com.atguigu.tingshu.vo.account.AccountLockResultVo;
import com.atguigu.tingshu.vo.account.AccountLockVo;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

/**
 * <p>
 * 产品列表API接口
 * </p>
 *
 * @author qy
 */
@FeignClient(value = "service-account") //不要指定降级，否则消费者无法感知账户的异常信息
public interface UserAccountFeignClient {

    @PostMapping("api/account/userAccount/initAccount/{userId}")
    Result initAccount(@PathVariable Long userId);

    @PostMapping("api/account/userAccount/check/lock")
    Result<AccountLockResultVo> checkLock(@RequestBody AccountLockVo accountLockVo);
}