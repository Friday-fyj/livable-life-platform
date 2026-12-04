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


/**
 * 登录态刷新拦截器：从请求头解析 token 并恢复用户信息到 ThreadLocal，
 * 同时刷新 Redis 中登录态的有效期，始终放行
 */
public class RefreshTokenInterceptor implements HandlerInterceptor {

    private StringRedisTemplate stringRedisTemplate;

    public RefreshTokenInterceptor(StringRedisTemplate stringRedisTemplate) {
        this.stringRedisTemplate = stringRedisTemplate;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        //1.获取请求头的token
        String token = request.getHeader("authorization");
        //2.判断token是否为空
        if (StrUtil.isBlank(token)) {
            //3.如果为空，放行，返回true
            return true;
        }
        //4.如果不为空，基于token从redis中获取用户信息
        String key = LOGIN_USER_KEY + token;
        Map<Object, Object> userMap = stringRedisTemplate.opsForHash().entries(key);

        //5.判断用户是否存在
        if (userMap.isEmpty()) {
            return true;
        }

        //6.将查询到的hash数据转换为UserDTO对象
        UserDTO userDTO = BeanUtil.fillBeanWithMap(userMap, new UserDTO(), false);

        // 7.如果有user,保存用户信息到ThreadLocal
        UserHolder.saveUser(userDTO);

        //8.刷新token的过期时间
        stringRedisTemplate.expire(key, LOGIN_USER_TTL, TimeUnit.MINUTES);

        //9.放行
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) throws Exception {
        //1.从ThreadLocal中移除用户信息
        UserHolder.removeUser();
    }
}
