package com.atguigu.tingshu.order.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.DelayQueue;
import java.util.concurrent.Delayed;
import java.util.concurrent.TimeUnit;

@Configuration
public class DelayTaskConfig {

    @Bean
    public DelayQueue<DelayTask> delayQueue(){
        return new DelayQueue<>();
    }

    public static class DelayTask implements Delayed {

        private long time; // 执行时间

        private Long orderId; // 订单编号

        public DelayTask(Long orderId) {
            // 不要太短，否则来不及
            this.time = System.currentTimeMillis() + TimeUnit.MINUTES.toMillis(2);
            this.orderId = orderId;
        }

        @Override
        public long getDelay(TimeUnit unit) {
            return this.time - System.currentTimeMillis();
        }

        @Override
        public int compareTo(Delayed o) {
            return (int)(this.time - ((DelayTask)o).time);
        }

        public Long getOrderId() {
            return orderId;
        }

        public void setOrderId(Long orderId) {
            this.orderId = orderId;
        }
    }
}