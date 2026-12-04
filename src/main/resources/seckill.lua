
--秒杀下单判断交给 Redis 脚本原子执行，减少数据库压力
--1.参数列表
--1.1优惠券id
local voucherId = ARGV[1]
--1.2用户id
local userId = ARGV[2]
--1.3订单id
local orderId = ARGV[3]

--2.数据key
--2.1库存key
local stockKey = "seckill:stock:" .. voucherId
--2.2订单key
local orderKey = "seckill:order:" .. voucherId

--脚本的业务
--3.1判断库存是否充足
local stock = redis.call("get", stockKey)
if stock == nil or stock == "" or tonumber(stock) <= 0 then
    return 1
end

--3.2判断用户是否下单
if (redis.call("sismember", orderKey, userId) == 1) then
    return 2
end

--3.4扣库存
redis.call('incrby', stockKey, -1)

--3.5下单(保存用户)
redis.call('sadd', orderKey, userId)

--3.6发送消息到队列中
redis.call('xadd', 'stream.orders', '*', 'userId', userId, 'voucherId', voucherId, 'id', orderId )

--3.7返回成功
return 0