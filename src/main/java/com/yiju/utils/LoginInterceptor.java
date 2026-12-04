package com.yiju.utils;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.util.StrUtil;
import com.yiju.dto.UserDTO;
import com.yiju.entity.User;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.servlet.HandlerInterceptor;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static com.yiju.utils.RedisConstants.LOGIN_USER_KEY;
import static com.yiju.utils.RedisConstants.LOGIN_USER_TTL;


//判断是否有用户的拦截器
public class LoginInterceptor implements HandlerInterceptor {
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        //1.判断是否需要拦截（根据ThreadLocal中是否有用户信息）
        if (UserHolder.getUser() == null) {
            //2.如果没有用户信息，拦截，返回401
            response.setStatus(401);
            return false;
        }
        //3.如果有用户信息，放行
        return true;
    }
}