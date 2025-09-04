package com.atguigu.tingshu.account.service.impl;

import com.atguigu.tingshu.account.mapper.UserAccountDetailMapper;
import com.atguigu.tingshu.account.mapper.UserAccountMapper;
import com.atguigu.tingshu.account.service.UserAccountService;
import com.atguigu.tingshu.common.constant.RedisConstant;
import com.atguigu.tingshu.common.constant.SystemConstant;
import com.atguigu.tingshu.common.execption.GuiguException;
import com.atguigu.tingshu.common.result.ResultCodeEnum;
import com.atguigu.tingshu.common.util.AuthContextHolder;
import com.atguigu.tingshu.model.account.UserAccount;
import com.atguigu.tingshu.model.account.UserAccountDetail;
import com.atguigu.tingshu.vo.account.AccountLockResultVo;
import com.atguigu.tingshu.vo.account.AccountLockVo;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.concurrent.TimeUnit;

@Slf4j
@Service
@SuppressWarnings({"unchecked", "rawtypes"})
public class UserAccountServiceImpl extends ServiceImpl<UserAccountMapper, UserAccount>
		implements UserAccountService {

	@Autowired
	private UserAccountMapper userAccountMapper;

	@Autowired
	private UserAccountDetailMapper detailMapper;

	@Autowired
	private RedisTemplate redisTemplate;

	@Transactional
	@Override
	public void saveAccount(Long userId) {
		UserAccount userAccount = new UserAccount();
		userAccount.setUserId(userId);
		this.save(userAccount);
	}

	@Transactional
	@Override
	public AccountLockResultVo checkLock(AccountLockVo accountLockVo) {

		// 保证幂等性：一个订单只能验余额锁余额一次
		String orderNo = accountLockVo.getOrderNo();
		Boolean flag = this.redisTemplate.opsForValue()
				.setIfAbsent(RedisConstant.ACCOUNT_IDEM_PREFIX + orderNo,
						"", RedisConstant.CACHE_TIMEOUT, TimeUnit.SECONDS);
		if (!flag){
			// 如果重复锁定，则查询已锁定信息
			AccountLockResultVo resultVo = (AccountLockResultVo) this.redisTemplate
					.opsForValue().get(RedisConstant.ACCOUNT_LOCK_PREFIX + orderNo);
			if (resultVo != null){
				return resultVo;
			}
			// 如果锁定信息为空，直接抛出异常，说明正在锁定中
			throw new GuiguException(ResultCodeEnum.ACCOUNT_LOCK_ERROR);
		}

		try {

			// 验余额
			UserAccount userAccount = this.userAccountMapper
					.check(accountLockVo.getUserId(), accountLockVo.getAmount());
			if (userAccount == null){
				throw new GuiguException(ResultCodeEnum.ACCOUNT_LESS);
			}

			// 锁余额
			if (this.userAccountMapper.lock(userAccount.getId(), accountLockVo.getAmount()) == 1) {
				// 记录账户变化明细
				UserAccountDetail accountDetail = new UserAccountDetail();
				accountDetail.setOrderNo(accountLockVo.getOrderNo());
				accountDetail.setTitle("账户锁定");
				accountDetail.setTradeType(SystemConstant.ACCOUNT_TRADE_TYPE_LOCK);
				accountDetail.setAmount(accountLockVo.getAmount());
				accountDetail.setUserId(accountLockVo.getUserId());
				this.detailMapper.insert(accountDetail);

				// 把锁定结果缓存到redis
				AccountLockResultVo lockResultVo = new AccountLockResultVo();
				BeanUtils.copyProperties(accountLockVo, lockResultVo);
				this.redisTemplate.opsForValue().set(RedisConstant
						.ACCOUNT_LOCK_PREFIX + orderNo, lockResultVo,
						RedisConstant.CACHE_TIMEOUT, TimeUnit.SECONDS);

				// 返回锁定结果
				return lockResultVo;
			}
			throw new GuiguException(ResultCodeEnum.ACCOUNT_LOCK_ERROR);
		} catch (Exception e) {
			// 删除幂等性的key，保证重试时，不会被认定为重复锁定
			this.redisTemplate.delete(RedisConstant.ACCOUNT_IDEM_PREFIX + orderNo);
			throw new RuntimeException(e);
		}
	}

	@Override
	public Page<UserAccountDetail> findUserAccountPage(String type, Integer page, Integer limit) {
		return this.detailMapper.selectPage(new Page<UserAccountDetail>(page, limit), new LambdaQueryWrapper<UserAccountDetail>()
				.eq(UserAccountDetail::getUserId, AuthContextHolder.getUserId())
				.eq(UserAccountDetail::getTradeType, type).orderByDesc(UserAccountDetail::getId));
	}
}
