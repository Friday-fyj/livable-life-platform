package com.yiju.service;

import com.yiju.dto.Result;
import com.yiju.entity.Blog;
import com.baomidou.mybatisplus.extension.service.IService;

/**
 * 博客服务接口
 */
public interface IBlogService extends IService<Blog> {

    Result queryHotBlog(Integer current);

    Result queryBlogById(Long id);

    Result likeBlog(Long id);

    Result queryBlogLikes(Long id);

    Result saveBlog(Blog blog);

    Result queryBlogOfFollow(Long max, Integer offset);
}
