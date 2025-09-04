package com.atguigu.tingshu.live.config;

import com.alibaba.fastjson.JSON;
import com.atguigu.tingshu.model.live.SocketMsg;
import jakarta.websocket.Session;
import org.springframework.util.CollectionUtils;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class ChatRoomUserContainer {

    // 以直播间的id作为key，以直播间中的用户id列表作为value
    private static Map<Long, List<Long>> userMap = new ConcurrentHashMap<>();
    // 维护每一个用户对应的session
    private static Map<Long, Session> sessionMap = new ConcurrentHashMap<>();

    // 加入直播间
    public static void join(Long roomId, Long userId, Session session){
        List<Long> userIds = userMap.get(roomId);
        if (CollectionUtils.isEmpty(userIds)){
            userIds = new ArrayList<>();
            userMap.put(roomId, userIds);
        }
        userIds.add(userId);
        // 同时把该用户对应的session记录到sessionMap中
        sessionMap.put(userId, session);
    }

    // 移除直播间
    public static void remove(Long roomId, Long userId){
        List<Long> userIds = userMap.get(roomId);
        if (CollectionUtils.isEmpty(userIds)){
            userIds = new ArrayList<>();
            userMap.put(roomId, userIds);
        }
        userIds.remove(userId);
        // 同时移除session
        sessionMap.remove(userId);
    }

    // 获取直播间人数
    public static Integer getCount(Long roomId){
        List<Long> userIds = userMap.get(roomId);
        if (CollectionUtils.isEmpty(userIds)){
            userIds = new ArrayList<>();
            userMap.put(roomId, userIds);
        }
        return userIds.size();
    }

    // 发送消息的方法
    public static void sendMsg(SocketMsg msg){
        // 判断消息的类型是否是心跳消息，如果是心跳消息则略过
        if (msg.getMsgType().equals(SocketMsg.MsgTypeEnum.HEART_BEAT.getCode())){
            return;
        }
        Long roomId = msg.getLiveRoomId();
        // 获取直播间用户列表
        List<Long> userIds = userMap.get(roomId);
        if (CollectionUtils.isEmpty(userIds)){
            return;
        }
        // 遍历所有用户群发消息
        userIds.forEach(userId -> {
            // 获取每一个用户对应的session
            Session session = sessionMap.get(userId);
            if (session == null){
                return;
            }
            session.getAsyncRemote().sendText(JSON.toJSONString(msg));
        });
    }
}
