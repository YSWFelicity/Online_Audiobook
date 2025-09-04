package com.atguigu.tingshu.payment.service.impl;

import com.atguigu.tingshu.account.client.RechargeInfoFeignClient;
import com.atguigu.tingshu.common.constant.KafkaConstant;
import com.atguigu.tingshu.common.constant.SystemConstant;
import com.atguigu.tingshu.common.execption.GuiguException;
import com.atguigu.tingshu.common.login.GuiGuLogin;
import com.atguigu.tingshu.common.result.Result;
import com.atguigu.tingshu.common.result.ResultCodeEnum;
import com.atguigu.tingshu.common.service.KafkaService;
import com.atguigu.tingshu.common.util.AuthContextHolder;
import com.atguigu.tingshu.model.account.RechargeInfo;
import com.atguigu.tingshu.model.album.TrackInfo;
import com.atguigu.tingshu.model.order.OrderInfo;
import com.atguigu.tingshu.model.payment.PaymentInfo;
import com.atguigu.tingshu.order.client.OrderInfoFeignClient;
import com.atguigu.tingshu.payment.config.WxPayV3Config;
import com.atguigu.tingshu.payment.service.PaymentInfoService;
import com.atguigu.tingshu.payment.service.WxPayService;
import com.atguigu.tingshu.payment.util.PayUtil;
import com.atguigu.tingshu.user.client.UserInfoFeignClient;
import com.atguigu.tingshu.vo.user.UserInfoVo;
import com.wechat.pay.java.core.exception.ServiceException;
import com.wechat.pay.java.core.exception.ValidationException;
import com.wechat.pay.java.core.notification.NotificationParser;
import com.wechat.pay.java.core.notification.RequestParam;
import com.wechat.pay.java.service.payments.jsapi.JsapiServiceExtension;
import com.wechat.pay.java.service.payments.jsapi.model.*;
import com.wechat.pay.java.service.payments.model.Transaction;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;

import java.util.HashMap;
import java.util.Map;

@Service
@Slf4j
public class WxPayServiceImpl implements WxPayService {

	@Autowired
	private PaymentInfoService paymentInfoService;

	@Resource
	private OrderInfoFeignClient orderInfoFeignClient;

	@Resource
	private UserInfoFeignClient userInfoFeignClient;

	@Resource
	private RechargeInfoFeignClient rechargeInfoFeignClient;

	@Resource
	private JsapiServiceExtension service;

	@Autowired
	private WxPayV3Config wxPayV3Config;

	@Resource
	private NotificationParser parser;

	@Autowired
	private KafkaService kafkaService;

	@GuiGuLogin
	@Override
	public Map<String, Object> createJsapi(String payType, String orderNo) {
		Long userId = AuthContextHolder.getUserId();
		if (payType.equals(SystemConstant.PAYMENT_TYPE_ORDER)){
			// 根据订单编号查询订单
			Result<OrderInfo> orderInfoResult = this.orderInfoFeignClient.getOrderInfo(orderNo);
			Assert.notNull(orderInfoResult, "发起预支付请求时，获取订单信息失败！");
			OrderInfo orderInfo = orderInfoResult.getData();
			// 判断订单是否存在
			if (orderInfo == null){
				// 你要支付的订单不存在
				throw new GuiguException(ResultCodeEnum.ILLEGAL_REQUEST);
			}

			// 判断订单的状态是否是未支付
			if (!orderInfo.getOrderStatus().equals(SystemConstant.ORDER_STATUS_UNPAID)) {
				throw new RuntimeException("当前订单不可支付！");
			}

			// 判断订单是否是当前用户的订单
			if (!userId.equals(orderInfo.getUserId())){
				throw new RuntimeException("当前订单不属于您！");
			}
		} else if (payType.equals(SystemConstant.PAYMENT_TYPE_RECHARGE)){
			Result<RechargeInfo> rechargeInfoResult = this.rechargeInfoFeignClient.getRechargeInfo(orderNo);
			Assert.notNull(rechargeInfoResult, "发起预支付请求时，获取充值信息失败！");
			RechargeInfo rechargeInfo = rechargeInfoResult.getData();
			if (rechargeInfo == null){
				throw new GuiguException(ResultCodeEnum.ILLEGAL_REQUEST);
			}

			if (!rechargeInfo.getRechargeStatus().equals(SystemConstant.ORDER_STATUS_UNPAID)) {
				throw new RuntimeException("当前充值不可支付！");
			}

			if (!userId.equals(rechargeInfo.getUserId())){
				throw new RuntimeException("当前充值不属于您！");
			}
		}

		// 记录对账记录（未支付状态）
		this.paymentInfoService.savePaymentInfo(payType, orderNo);

		// 调用微信的远程接口，发起预支付，获取支付时所需的参数
		PrepayRequest request = new PrepayRequest();
		Amount amount = new Amount();
		// 注意：注意 注意：一定要写1
		amount.setTotal(1);
		request.setAmount(amount);
		request.setAppid(this.wxPayV3Config.getAppid());
		request.setMchid(this.wxPayV3Config.getMerchantId());
		request.setDescription("谷粒随享支付平台");
		request.setNotifyUrl(this.wxPayV3Config.getNotifyUrl());
		request.setOutTradeNo(orderNo);
		// 未来支付对象
		Payer payer = new Payer();
		// 根据用户id查询用户
		Result<UserInfoVo> userInfoResult = this.userInfoFeignClient.getUserById(userId);
		UserInfoVo userInfoVo = userInfoResult.getData();
		payer.setOpenid(userInfoVo.getWxOpenId());
		request.setPayer(payer);
		// 调用下单方法，得到应答
		PrepayWithRequestPaymentResponse response = this.service.prepayWithRequestPayment(request);
		System.out.println(response);

		// 组装支付参数，返回给前端。由前端发起真正的支付
		Map<String, Object> map = new HashMap<>();
		map.put("timeStamp", response.getTimeStamp());
		map.put("nonceStr", response.getNonceStr());
		map.put("package", response.getPackageVal());
		map.put("signType", response.getSignType());
		map.put("paySign", response.getPaySign());
		return map;
	}

	@Override
	public ResponseEntity asyncNotify(HttpServletRequest request) {
		// 构造 RequestParam
		RequestParam requestParam = new RequestParam.Builder()
				.serialNumber(request.getHeader("Wechatpay-Serial"))
				.nonce(request.getHeader("Wechatpay-Nonce"))
				.signature(request.getHeader("Wechatpay-Signature"))
				.timestamp(request.getHeader("Wechatpay-Timestamp"))
				.body(PayUtil.readData(request))
				.build();

		try {
			// 以支付通知回调为例，验签、解密并转换成 Transaction
			Transaction transaction = parser.parse(requestParam, Transaction.class);
			// 支付成功：对账记录更新为已支付；订单状态更新为已支付
			PaymentInfo paymentInfo = this.paymentInfoService.updatePaymentStatus(transaction);
			if (paymentInfo != null) {
				// 判断充值 还是 订单
				if (paymentInfo.getPaymentType().equals(SystemConstant.PAYMENT_TYPE_ORDER)) {
					this.kafkaService.sendMsg(KafkaConstant.QUEUE_ORDER_PAY_SUCCESS, paymentInfo.getOrderNo());
				} else {
					// 充值
					this.kafkaService.sendMsg(KafkaConstant.QUEUE_RECHARGE_PAY_SUCCESS, paymentInfo.getOrderNo());
				}
			}
		} catch (ValidationException e) {
			// 返回失败
			Map<String, Object> map = new HashMap<>();
			map.put("code", "FAIL");
			return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(map);
		}

		// 处理成功，返回 200 OK 状态码
		return ResponseEntity.status(HttpStatus.OK).body(null);
	}

	@Override
	public Boolean queryPayStatus(String orderNo) {

		QueryOrderByOutTradeNoRequest queryRequest = new QueryOrderByOutTradeNoRequest();
		queryRequest.setOutTradeNo(orderNo);
		queryRequest.setMchid(this.wxPayV3Config.getMerchantId());

		try {
			Transaction result = service.queryOrderByOutTradeNo(queryRequest);
			if (result.getTradeState().equals(Transaction.TradeStateEnum.SUCCESS)){
				return true;
			}
		} catch (ServiceException e) {
			// API返回失败, 例如ORDER_NOT_EXISTS
			System.out.printf("code=[%s], message=[%s]\n", e.getErrorCode(), e.getErrorMessage());
			System.out.printf("reponse body=[%s]\n", e.getResponseBody());
		}
		return false;
	}


}
