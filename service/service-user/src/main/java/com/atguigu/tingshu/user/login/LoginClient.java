package com.atguigu.tingshu.user.login;

import org.springframework.beans.BeansException;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class LoginClient implements ApplicationContextAware {

    private static final Map<Integer, LoginService> MAP = new ConcurrentHashMap<>();


    @Override
    public void setApplicationContext(ApplicationContext applicationContext) throws BeansException {
        Map<String, Object> beanMap = applicationContext.getBeansWithAnnotation(LoginTypeBean.class);
        if(CollectionUtils.isEmpty(beanMap)){
            return;
        }
        Collection<Object> beans = beanMap.values();
        beans.forEach(bean -> {
            LoginTypeBean annotation = bean.getClass().getAnnotation(LoginTypeBean.class);
            MAP.put(annotation.value().type,(LoginService)bean);
        });
    }

    public Map<String, Object> login(Integer type, String code){
        return MAP.get(type).login(code);
    }
}
