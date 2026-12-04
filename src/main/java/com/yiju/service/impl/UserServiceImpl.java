package com.yiju.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.bean.copier.CopyOptions;
import cn.hutool.core.util.RandomUtil;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.yiju.dto.LoginFormDTO;
import com.yiju.dto.Result;
import com.yiju.dto.UserDTO;
import com.yiju.entity.User;
import com.yiju.mapper.UserMapper;
import com.yiju.service.IUserService;
import com.yiju.utils.RegexUtils;
import com.yiju.utils.UserHolder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.connection.BitFieldSubCommands;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.RestController;

import javax.annotation.Resource;
import javax.servlet.http.HttpSession;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static com.yiju.utils.RedisConstants.*;
import static com.yiju.utils.SystemConstants.USER_NICK_NAME_PREFIX;

/**
 * 用户服务实现
 */
@Slf4j
@Service
public class UserServiceImpl extends ServiceImpl<UserMapper, User> implements IUserService {

    @Resource
    private StringRedisTemplate stringRedisTemplate;


    // 发送手机验证码
    @Override
    public Result sendcode(String phone, HttpSession session) {
        //1.校验手机号
        if (RegexUtils.isPhoneInvalid(phone)) {
            //2.手机号格式错误,返回错误信息
            return Result.fail("手机号格式错误");
        }

        //3.符合，生成验证码
        String code = RandomUtil.randomNumbers(6);

        //4.将验证码保存到redis中
        stringRedisTemplate.opsForValue().set(LOGIN_CODE_KEY + phone, code, LOGIN_CODE_TTL, TimeUnit.MINUTES);

        //5.发送验证码
        log.debug("发送短信验证码成功，验证码: {}", code);

        //6.返回成功
        return Result.ok();
    }


    // 短信登录
    @Override
    public Result login(LoginFormDTO loginForm, HttpSession session) {
        //1.校验手机号
        String phone = loginForm.getPhone();
        if (RegexUtils.isPhoneInvalid(phone)) {
            //2.手机号格式错误,返回错误信息
            return Result.fail("手机号格式错误");
        }

        //3.符合，校验验证码
        //3.1 从redis中获取验证码
        String cacheCode = stringRedisTemplate.opsForValue().get(LOGIN_CODE_KEY + phone);
        //3.2 从登录表单中获取验证码
        String code = loginForm.getCode();
        //3.3 校验验证码是否一致
        if (cacheCode == null || !cacheCode.equals(code)) {
            //4.验证码错误,返回错误信息
            return Result.fail("验证码错误");
        }

        //5.符合，根据手机号查询用户
        User user = query().eq("phone", phone).one();

        //6.判断用户是否存在
        if (user == null) {
            //7.用户不存在,创建新用户
            user = createUserWithPhone(phone);
        }

        //8.保存用户信息到redis中
        //8.1随机生成token
        String token = UUID.randomUUID().toString();
        //8.2把用户信息压缩成UserDTO,再返回给前端
        UserDTO userDTO = BeanUtil.copyProperties(user, UserDTO.class);

        //8.3将UserDTO转为HashMap储存,把userDTO中的值转换为字符串
        Map<String, Object> userMap = BeanUtil.beanToMap(userDTO,new HashMap<>(),
                CopyOptions.create()
                        .setIgnoreNullValue(true)
                        .setFieldValueEditor((fieldName, fieldValue) -> fieldValue.toString())
                );

        //8.4将token和用户信息保存到redis中
        String tokenKey = LOGIN_USER_KEY + token;
        stringRedisTemplate.opsForHash().putAll(tokenKey, userMap);
        //8.5设置token过期时间
        stringRedisTemplate.expire(tokenKey, LOGIN_USER_TTL, TimeUnit.MINUTES);


        //9返回token给前端
        return Result.ok(token);
    }

    // 签到
    @Override
    public Result sign() {
        //1.获取当前登录用户
        Long userId = UserHolder.getUser().getId();
        //2.获取日期
        LocalDateTime now = LocalDateTime.now();
        //3.拼接key
        String keySuffix = now.format(DateTimeFormatter.ofPattern(":yyyyMM"));
        String key = USER_SIGN_KEY + userId + keySuffix;
        //4.获取今天是本月的第几天
        int dayOfMonth = now.getDayOfMonth();
        //5.写入Redis SETBIT key offset 1
        stringRedisTemplate.opsForValue().setBit(key, dayOfMonth - 1, true);
        return Result.ok();
    }

    // 连续签到次数
    @Override
    public Result signCount() {
        //1.获取当前登录用户
        Long userId = UserHolder.getUser().getId();
        //2.获取日期
        LocalDateTime now = LocalDateTime.now();
        //3.拼接key
        String keySuffix = now.format(DateTimeFormatter.ofPattern(":yyyyMM"));
        String key = USER_SIGN_KEY + userId + keySuffix;
        //4.获取今天是本月的第几天
        int dayOfMonth = now.getDayOfMonth();
        //5.获取本月截至今天的签到记录（bitField返回十进制数值）
        List<Long> result = stringRedisTemplate.opsForValue().bitField(
                key,
                BitFieldSubCommands.create()
                        .get(BitFieldSubCommands.BitFieldType.unsigned(dayOfMonth)).valueAt(0)
        );

        if (result == null || result.isEmpty()) {
            return Result.ok(0);
        }

        Long num = result.get(0);
        if (num == null || num == 0) {
            return Result.ok(0);
        }
        //6.统计连续签到次数
        int count = 0;
        while (true) {
            //6.1让这个数字与1做与运算，得到数字的最后一个bit位
            if ((num & 1) == 0) {
                //如果为0，说明没有签到，跳出循环
                break;
            } else {
                //如果为1，说明有签到，count++
                count++;
            }
            //6.2将数字右移一位，继续判断
            num >>>= 1;
        }
        return Result.ok(count);
    }


    // 创建新用户
    private User createUserWithPhone(String phone) {
        //1.创建新用户
        User user = new User();
        user.setPhone(phone);
        user.setNickName(USER_NICK_NAME_PREFIX + RandomUtil.randomString(10));
        //2.保存用户
        save(user);
        return user;
    }
}