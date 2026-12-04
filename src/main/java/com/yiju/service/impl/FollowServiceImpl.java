package com.yiju.service.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.yiju.dto.Result;
import com.yiju.dto.UserDTO;
import com.yiju.entity.Follow;
import com.yiju.entity.User;
import com.yiju.mapper.FollowMapper;
import com.yiju.service.IFollowService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.yiju.service.IUserService;
import com.yiju.utils.UserHolder;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * 关注服务实现
 */
@Service
public class FollowServiceImpl extends ServiceImpl<FollowMapper, Follow> implements IFollowService {

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Resource
    private IUserService userService;

    @Override
    public Result follow(Long followUserId, Boolean isFollow) {
        //1.获取登录的用户
        Long userId = UserHolder.getUser().getId();
        String key = "follow:" + userId;
        //判断是否关注过
        if (isFollow) {
            //关注
            Follow follow = new Follow();
            follow.setUserId(userId);
            follow.setFollowUserId(followUserId);
            boolean isSuccess = save(follow);
            if (isSuccess) {
                //关注成功，将关注的用户id写入Redis Set，用于共同关注统计
                stringRedisTemplate.opsForSet().add(key, followUserId.toString());
            }

        } else {
            //取消关注
            remove(new QueryWrapper<Follow>()
                    .eq("user_id", userId).eq("follow_user_id", followUserId));

            //从Redis Set中移除该用户id
            stringRedisTemplate.opsForSet().remove(key, followUserId.toString());
        }
        return Result.ok();

    }

    @Override
    public Result isFollow(Long followUserId) {
        //1.获取登录的用户
        Long userId = UserHolder.getUser().getId();
        //2.查询是否关注过
        Integer count = query().eq("user_id", userId).eq("follow_user_id", followUserId).count();
        return Result.ok(count > 0);
    }

    @Override
    public Result followCommons(Long id) {
        //1.获取当前用户
        Long userId = UserHolder.getUser().getId();
        String key1 = "follow:" + userId;
        String key2 = "follow:" + id;
        //2.查询共同好友
        Set<String> intersect = stringRedisTemplate.opsForSet().intersect(key1, key2);

        if (intersect == null || intersect.isEmpty()) {
            //无交集
            return Result.ok(Collections.emptyList());
        }
        //3.解析id集合，转换long类型
        List<Long> ids = intersect.stream().map(Long::valueOf).collect(Collectors.toList());

        List<UserDTO> users = userService.listByIds(ids)
                .stream()
                .map(User -> BeanUtil.copyProperties(User, UserDTO.class))
                .collect(Collectors.toList());

        return Result.ok(users);
    }
}
