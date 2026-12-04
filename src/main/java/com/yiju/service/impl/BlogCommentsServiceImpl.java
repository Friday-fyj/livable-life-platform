package com.yiju.service.impl;

import com.yiju.entity.BlogComments;
import com.yiju.mapper.BlogCommentsMapper;
import com.yiju.service.IBlogCommentsService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

/**
 * 博客评论服务实现
 */
@Service
public class BlogCommentsServiceImpl extends ServiceImpl<BlogCommentsMapper, BlogComments> implements IBlogCommentsService {

}
