package com.atguigu.tingshu.dispatch.job;

import com.atguigu.tingshu.common.result.Result;
import com.atguigu.tingshu.common.result.ResultCodeEnum;
import com.atguigu.tingshu.dispatch.mapper.XxlJobLogMapper;
import com.atguigu.tingshu.model.dispatch.XxlJobLog;
import com.atguigu.tingshu.user.client.UserInfoFeignClient;
import com.xxl.job.core.context.XxlJobHelper;
import com.xxl.job.core.handler.annotation.XxlJob;
import jakarta.annotation.Resource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.text.SimpleDateFormat;
import java.util.Date;

@Component
public class UserJobHandler {

    @Resource
    private UserInfoFeignClient userInfoFeignClient;

    @Autowired
    private XxlJobLogMapper xxlJobLogMapper;

    @XxlJob("userUpdateUserVipStatus")
    public void updateUserVipStatus(){
        // 任务的起始时间
        long startTime = System.currentTimeMillis();
        XxlJobLog xxlJobLog = new XxlJobLog();
        // 任务id
        xxlJobLog.setJobId(XxlJobHelper.getJobId());
        // 如果执行失败设置为0
        xxlJobLog.setStatus(0);
        xxlJobLog.setError("openfeign调用失败！");
        try {
            SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
            Result result = this.userInfoFeignClient.updateUserVipStatus(format.format(new Date()));
            // 如果执行成功，设置为1
            if (result != null && result.getCode().equals(ResultCodeEnum.SUCCESS.getCode())) {
                xxlJobLog.setStatus(1);
                xxlJobLog.setError(null);
            }
        } catch (Exception e) {
            xxlJobLog.setError("openfeign调用失败！异常信息：" + e.getMessage());
            throw new RuntimeException(e);
        } finally {
            // 不管是否执行成功，都要记录任务的执行时间
            xxlJobLog.setTimes((int)(System.currentTimeMillis() - startTime));
            // 保存执行日志
            this.xxlJobLogMapper.insert(xxlJobLog);
        }
    }
}
