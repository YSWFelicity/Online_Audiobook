package com.atguigu.tingshu.user.login;

import java.util.Map;

public interface LoginService {
    Map<String, Object> login(String code);

}
