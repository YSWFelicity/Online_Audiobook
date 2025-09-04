package com.atguigu.tingshu.common.login;

import com.alibaba.csp.sentinel.util.StringUtil;
import com.atguigu.tingshu.common.constant.RedisConstant;
import com.atguigu.tingshu.common.execption.GuiguException;
import com.atguigu.tingshu.common.result.ResultCodeEnum;
import com.atguigu.tingshu.common.util.AuthContextHolder;
import com.atguigu.tingshu.model.user.UserInfo;
import com.atguigu.tingshu.vo.user.UserInfoVo;
import io.micrometer.common.util.StringUtils;
import jakarta.servlet.http.HttpServletRequest;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

@Aspect
@Component
public class GuiGuAspect {

    @Autowired
    private RedisTemplate redisTemplate;
/*
* 环绕通知有四个特征
* */
    @Around("@annotation(guiGuLogin)")
    public Object auth(ProceedingJoinPoint joinPoint, GuiGuLogin guiGuLogin) throws Throwable {

        //获取HttpServletRequest对象
        ServletRequestAttributes requestAttributes = (ServletRequestAttributes)RequestContextHolder.getRequestAttributes();
        HttpServletRequest request = requestAttributes.getRequest();

        //获取token
        String token = request.getHeader("token");
        //判断token是否为空，如果不为空
        UserInfoVo userInfoVo = null;
        if(StringUtils.isNotBlank(token)){
            //查询redis中的登录信息
            userInfoVo = (UserInfoVo)this.redisTemplate.opsForValue().get(RedisConstant.USER_LOGIN_KEY_PREFIX + token);
            if(userInfoVo != null){
                AuthContextHolder.setUserId(userInfoVo.getId());
                AuthContextHolder.setUsername(userInfoVo.getNickname());
            }
        }
        //如果没有登录并且是必须登录的情况下，应该抛出异常提示未登录
        if(guiGuLogin.required() && userInfoVo == null){
            throw new GuiguException(ResultCodeEnum.LOGIN_AUTH);
        }

        //执行目标方法
        Object result = joinPoint.proceed(joinPoint.getArgs());

        //释放ThreadLocal,防止内存泄漏
        AuthContextHolder.removeUserId();
        AuthContextHolder.removeUsername();

        return result;
    }
}
