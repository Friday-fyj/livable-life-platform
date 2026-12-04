package com.yiju.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.yiju.dto.LoginFormDTO;
import com.yiju.dto.Result;
import com.yiju.entity.User;

import javax.servlet.http.HttpSession;

/**
 * 用户服务接口
 */
public interface IUserService extends IService<User> {

    Result sendcode(String phone, HttpSession session);

    Result login(LoginFormDTO loginForm, HttpSession session);

    Result sign();

    Result signCount();
}
