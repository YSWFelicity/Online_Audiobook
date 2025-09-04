package com.atguigu.tingshu.live.api;

import com.alibaba.fastjson.JSON;
import com.atguigu.tingshu.common.constant.RedisConstant;
import com.atguigu.tingshu.live.config.ChatRoomUserContainer;
import com.atguigu.tingshu.model.live.FromUser;
import com.atguigu.tingshu.model.live.SocketMsg;
import com.atguigu.tingshu.vo.user.UserInfoVo;
import jakarta.websocket.*;
import jakarta.websocket.server.PathParam;
import jakarta.websocket.server.ServerEndpoint;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Controller;

import java.util.Date;
import java.util.Objects;

@Slf4j
// 多例的：以前玩的controller都是单例的
@Controller
@ServerEndpoint("/api/websocket/{roomId}/{token}")
public class WebSocketApiController {

    private static RedisTemplate redisTemplate;

    @Autowired
    public void setRedisTemplate(RedisTemplate redisTemplate) {
        WebSocketApiController.redisTemplate = redisTemplate;
    }

    @OnOpen
    public void onOpen(Session session, @PathParam("roomId")Long roomId, @PathParam("token")String token){
        System.out.println("建立链接==========================");
        // 根据token获取用户id
        UserInfoVo userInfoVo = (UserInfoVo)redisTemplate.opsForValue().get(RedisConstant.USER_LOGIN_KEY_PREFIX + token);
        Long userId = userInfoVo.getId();

        // 加入聊天室
        ChatRoomUserContainer.join(roomId, userId, session);

        // 群发消息，提示：xxx进入了直播间
        SocketMsg msg = new SocketMsg();
        msg.setMsgType(SocketMsg.MsgTypeEnum.JOIN_CHAT.getCode());
        msg.setTime(new Date().toString());
        msg.setMsgContent(userInfoVo.getNickname() + "进入了直播间！");
        msg.setLiveRoomId(roomId);
        // 组装发送者
        FromUser fromUser = new FromUser();
        BeanUtils.copyProperties(userInfoVo, fromUser);
        fromUser.setUserId(userInfoVo.getId());
        msg.setFromUser(fromUser);
//        ChatRoomUserContainer.sendMsg(msg);
        redisTemplate.convertAndSend(RedisConstant.LIVE_MESSAGE_CHANNEL, msg);
    }

    @OnMessage
    public void onMessage(Session session, @PathParam("roomId")Long roomId, String msg){
        // ChatRoomUserContainer.sendMsg(JSON.parseObject(msg, SocketMsg.class));
        redisTemplate.convertAndSend(RedisConstant.LIVE_MESSAGE_CHANNEL, JSON.parseObject(msg, SocketMsg.class));
    }

    @OnClose
    public void onClose(@PathParam("roomId")Long roomId, @PathParam("token")String token){
        // 根据token获取用户id
        UserInfoVo userInfoVo = (UserInfoVo)redisTemplate.opsForValue().get(RedisConstant.USER_LOGIN_KEY_PREFIX + token);
        Long userId = userInfoVo.getId();
        ChatRoomUserContainer.remove(roomId, userId);

        // 群发消息，提示：xxx离开了直播间
        SocketMsg msg = new SocketMsg();
        msg.setMsgType(SocketMsg.MsgTypeEnum.CLOSE_SOCKET.getCode());
        msg.setTime(new Date().toString());
        msg.setMsgContent(userInfoVo.getNickname() + "离开了直播间！");
        msg.setLiveRoomId(roomId);
        // 组装发送者
        FromUser fromUser = new FromUser();
        BeanUtils.copyProperties(userInfoVo, fromUser);
        fromUser.setUserId(userInfoVo.getId());
        msg.setFromUser(fromUser);
//        ChatRoomUserContainer.sendMsg(msg);
        redisTemplate.convertAndSend(RedisConstant.LIVE_MESSAGE_CHANNEL, msg);
    }

    @OnError
    public void onError(Throwable ex){
        log.error("websocket链接出错！错误信息：{}", ex.getMessage());
    }
}
