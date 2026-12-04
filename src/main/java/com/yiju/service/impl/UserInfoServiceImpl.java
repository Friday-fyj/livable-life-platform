package com.yiju.service.impl;

import com.yiju.entity.UserInfo;
import com.yiju.mapper.UserInfoMapper;
import com.yiju.service.IUserInfoService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

/**
 * 用户信息服务实现
 */
@Service
public class UserInfoServiceImpl extends ServiceImpl<UserInfoMapper, UserInfo> implements IUserInfoService {

}
