package com.yiju.service.impl;

import cn.hutool.core.bean.BeanUtil;
import com.yiju.dto.Result;
import com.yiju.entity.SeckillVoucher;
import com.yiju.entity.VoucherOrder;
import com.yiju.mapper.VoucherOrderMapper;
import com.yiju.service.ISeckillVoucherService;
import com.yiju.service.IVoucherOrderService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.yiju.utils.RedisIdWorker;
import com.yiju.utils.SimpleRedisLock;
import com.yiju.utils.UserHolder;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.aop.framework.AopContext;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.connection.stream.*;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.annotation.PostConstruct;
import javax.annotation.Resource;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 优惠券订单服务实现类
 */
@Service
public class VoucherOrderServiceImpl extends ServiceImpl<VoucherOrderMapper, VoucherOrder> implements IVoucherOrderService {

    @Resource
    private RedisIdWorker redisIdWorker;

    @Resource
    private ISeckillVoucherService seckillVoucherService;

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Resource
    private RedissonClient redissonClient;

    @Resource
    private IVoucherOrderService proxy;

    //引入lua脚本对象
    private static final DefaultRedisScript<Long> SECKILL_SCRIPT;
    static {
        SECKILL_SCRIPT = new DefaultRedisScript<>();
        SECKILL_SCRIPT.setLocation((org.springframework.core.io.Resource) new ClassPathResource("seckill.lua"));
        SECKILL_SCRIPT.setResultType(Long.class);
    }

    //秒杀订单异步处理线程池
    private final ExecutorService SECKILL_ORDER_EXECUTOR = Executors.newSingleThreadExecutor();

    //容器启动时提交订单处理任务
    @PostConstruct
    public void init() {
        SECKILL_ORDER_EXECUTOR.submit(new VoucherOrderHandler());
    }

    private final String queueName = "stream.orders";

    private class VoucherOrderHandler implements Runnable {

        @Override
        public void run() {
            while (true) {
                try {
                    //1.从消息队列中读取订单消息
                    List<MapRecord<String, Object, Object>> list = stringRedisTemplate.opsForStream().read(
                            Consumer.from("g1", "c1"),
                            StreamReadOptions.empty().count(1).block(Duration.ofSeconds(2)),
                            StreamOffset.create(queueName, ReadOffset.lastConsumed())
                    );

                    //2.判断是否获取到订单信息
                    if (list == null || list.isEmpty()) {
                        //2.1未读取到消息，继续下一次循环
                        continue;
                    }

                    //3.解析订单信息
                    MapRecord<String, Object, Object> record = list.get(0);
                    Map<Object, Object> values = record.getValue();
                    VoucherOrder voucherOrder = BeanUtil.fillBeanWithMap(values,new VoucherOrder(),true);

                    //4.处理订单
                    handleVoucherOrder(voucherOrder);

                    //5.ACK确认消息已处理
                    stringRedisTemplate.opsForStream().acknowledge(queueName, "g1", record.getId());

                } catch (Exception e) {
                    log.error("处理订单异常", e);
                    //6.处理异常时，转向pending列表处理未确认消息
                    handlePendingList();
                }
            }
        }
        //处理pending列表中的未确认订单
        private void handlePendingList() {
            while (true) {
                try {
                    //1.从pending列表中读取未确认的订单消息
                    List<MapRecord<String, Object, Object>> list = stringRedisTemplate.opsForStream().read(
                            Consumer.from("g1", "c1"),
                            StreamReadOptions.empty().count(1),
                            StreamOffset.create(queueName, ReadOffset.from("0"))
                    );

                    //2.判断是否获取pending列表中的订单信息
                    if (list == null || list.isEmpty()) {
                        //2.1没有获取到pending列表中的订单信息，结束循环
                        break;
                    }

                    //3.解析订单信息
                    MapRecord<String, Object, Object> record = list.get(0);
                    Map<Object, Object> values = record.getValue();
                    VoucherOrder voucherOrder = BeanUtil.fillBeanWithMap(values,new VoucherOrder(),true);

                    //4.处理订单
                    handleVoucherOrder(voucherOrder);

                    //5.ACK确认消息已处理
                    stringRedisTemplate.opsForStream().acknowledge(queueName, "g1", record.getId());

                } catch (Exception e) {
                    log.error("处理订单异常", e);
                    try {
                        Thread.sleep(20);
                    } catch (InterruptedException interruptedException) {
                        interruptedException.printStackTrace();
                    }
                }
            }
        }

    }

    //通过Lua脚本在Redis中判断秒杀资格，订单写入Stream后由异步线程消费处理
    @Override
    public Result seckillVoucher(Long voucherId) {

        //获取用户id
        Long userId = UserHolder.getUser().getId();

        //获取订单id
        long orderId = redisIdWorker.nextId("order:");

        //1.执行lua脚本
        Long result = stringRedisTemplate.execute(
                SECKILL_SCRIPT,
                Collections.emptyList(),
                voucherId.toString(),
                userId.toString(),
                String.valueOf(orderId)
        );

        //2.判断秒杀资格
        int r = result.intValue();
        if (r != 0) {
            //2.1不为0，代表没有购买资格
            return Result.fail(r == 1 ? "库存不足" : "不允许重复下单");
        }

        //3.获取代理对象
        proxy = (IVoucherOrderService) AopContext.currentProxy();

        //4.返回订单id
        return Result.ok(orderId);
    }


    /*@Override
    public Result seckillVoucher(Long voucherId) {
        //1.查询优惠券
        SeckillVoucher voucher = seckillVoucherService.getById(voucherId);
        //2.判断秒杀是否开启
        if (voucher.getBeginTime().isAfter(LocalDateTime.now())) {
            return Result.fail("秒杀未开启");
        }
        //3.判断秒杀是否结束
        if (voucher.getEndTime().isBefore(LocalDateTime.now())) {
            return Result.fail("秒杀已结束");
        }
        //4.判断库存是否充足
        if (voucher.getStock() <= 0) {
            return Result.fail("库存不足");
        }

        //创建订单
        Long userId = UserHolder.getUser().getId();

        //基于Redisson分布式锁，防止集群环境下同一用户重复下单
        //创建锁对象
        //SimpleRedisLock lock = new SimpleRedisLock("order:" + userId, stringRedisTemplate);

        //基于redission创建锁对象
        RLock lock = redissonClient.getLock("lock:order:" + userId);
        
        //获取锁
        boolean isLock = lock.tryLock();
        //判断锁是否获取成功
        if (!isLock) {
            //获取失败
            return Result.fail("不允许重复下单");
        }

        //获取锁成功
        try {
            //使用代理对象调用事务，避免事务失效
            IVoucherOrderService proxy = (IVoucherOrderService) AopContext.currentProxy();
            return proxy.createVoucherOrder(voucherId);
        } finally {
            //释放锁
            lock.unlock();
        }

        //按用户id加锁（intern()保证同一用户对应同一锁对象），不同用户可并行下单
        //锁加在事务外，事务提交后再释放锁，避免同一用户并发请求重复创建订单
        synchronized (userId.toString().intern()) {
            //使用代理对象调用事务，避免事务失效
            IVoucherOrderService proxy = (IVoucherOrderService) AopContext.currentProxy();
            return proxy.createVoucherOrder(voucherId);
        }
    }*/


    //使用Redisson分布式锁，防止同一用户重复下单
     private void handleVoucherOrder(VoucherOrder voucherOrder) {
        //1.获取用户
        Long userId = voucherOrder.getUserId();
        //2.创建锁对象
        RLock lock = redissonClient.getLock("lock:order:" + userId);
        //3.获取锁
        boolean isLock = lock.tryLock();
        //4.判断锁是否获取成功
        if (!isLock) {
            //获取失败
            log.error("不允许重复下单");
            return;
        }
        //5.获取锁成功
        try {
            //6.调用创建订单方法
            proxy.createVoucherOrder(voucherOrder);
        } finally {
            //7.释放锁
            lock.unlock();
        }
    }


    /*
     * 创建订单，需要保持数据一致性，添加事务
     */
    @Transactional
    public void createVoucherOrder(VoucherOrder voucherOrder) {
        //一人一单：校验是否已购买
        Long userId = voucherOrder.getUserId();

        //查询该用户该优惠券的订单数
        int count = query().eq("user_id", userId).eq("voucher_id", voucherOrder.getVoucherId()).count();
        if (count > 0) {
            log.error("该用户已购买过");
            return;
        }

        //扣减库存（乐观锁）
        boolean success = seckillVoucherService.update()
                .setSql("stock = stock - 1")
                .eq("voucher_id", voucherOrder.getVoucherId())
                .gt("stock", 0)
                .update();
        if (!success) {
            //扣减失败
            log.error("库存不足");
            return;
        }
        //7.创建订单
        save(voucherOrder);
    }


    /*
     * 创建订单，需要保持数据一致性，添加事务
     */

    /*@Transactional
    public Result createVoucherOrder(Long voucherId) {
        //一人一单：校验是否已购买
        Long userId = UserHolder.getUser().getId();
        //查询该用户该优惠券的订单数
        int count = query().eq("user_id", userId).eq("voucher_id", voucherId).count();
        if (count > 0) {
            return Result.fail("该用户已购买过");
        }


        //扣减库存（乐观锁）
        boolean success = seckillVoucherService.update()
                .setSql("stock = stock - 1")
                .eq("voucher_id", voucherId)
                .gt("stock", 0)
                .update();
        if (!success) {
            return Result.fail("库存不足");
        }
        //7.创建订单
        VoucherOrder voucherOrder = new VoucherOrder();
        //7.1设置订单id
        Long orderId = redisIdWorker.nextId("order");
        voucherOrder.setId(orderId);
        //7.2设置用户id
        voucherOrder.setUserId(userId);
        //7.3设置优惠券id
        voucherOrder.setVoucherId(voucherId);
        save(voucherOrder);

        return Result.ok(orderId);
    }*/
}