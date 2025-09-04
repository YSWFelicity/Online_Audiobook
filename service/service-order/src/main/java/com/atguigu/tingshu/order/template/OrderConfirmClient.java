package com.atguigu.tingshu.order.template;

import com.atguigu.tingshu.vo.order.OrderInfoVo;
import com.atguigu.tingshu.vo.order.TradeVo;
import org.springframework.beans.BeansException;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

import java.util.Collection;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class OrderConfirmClient implements ApplicationContextAware {

    private static final Map<String, OrderConfirmTemplate> MAP = new ConcurrentHashMap<>();

    @Override
    public void setApplicationContext(ApplicationContext applicationContext) throws BeansException {
        Map<String, Object> beanMap = applicationContext.getBeansWithAnnotation(OrderConfirmBean.class);
        if (CollectionUtils.isEmpty(beanMap)){
            return;
        }
        Collection<Object> beans = beanMap.values();
        beans.forEach(bean -> {
            OrderConfirmBean annotation = bean.getClass().getAnnotation(OrderConfirmBean.class);
            MAP.put(annotation.value().type, (OrderConfirmTemplate) bean);
        });
    }

    public OrderInfoVo trade(TradeVo tradeVo){
        return MAP.get(tradeVo.getItemType()).trade(tradeVo);
    }
}