package com.yiju.service;

import com.yiju.dto.Result;
import com.yiju.entity.Follow;
import com.baomidou.mybatisplus.extension.service.IService;

/**
 * 关注服务接口
 */
public interface IFollowService extends IService<Follow> {

    Result follow(Long followUserId, Boolean isFollow);

    Result isFollow(Long followUserId);

    Result followCommons(Long id);
}
