package com.atguigu.tingshu.order.api;

import com.atguigu.tingshu.common.login.GuiGuLogin;
import com.atguigu.tingshu.common.result.Result;
import com.atguigu.tingshu.model.order.OrderInfo;
import com.atguigu.tingshu.order.service.OrderInfoService;
import com.atguigu.tingshu.vo.order.OrderInfoVo;
import com.atguigu.tingshu.vo.order.TradeVo;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Tag(name = "订单管理")
@RestController
@RequestMapping("api/order/orderInfo")
@SuppressWarnings({"unchecked", "rawtypes"})
public class OrderInfoApiController {

	@Autowired
	private OrderInfoService orderInfoService;

	@GuiGuLogin
	@PostMapping("trade")
	public Result<OrderInfoVo> trade(@RequestBody TradeVo tradeVo){
		OrderInfoVo orderInfoVo = this.orderInfoService.trade(tradeVo);
		return Result.ok(orderInfoVo);
	}

	@GuiGuLogin
	@PostMapping("submitOrder")
	public Result<Map> submitOrder(@RequestBody OrderInfoVo orderInfoVo){
		this.orderInfoService.submitOrder(orderInfoVo);
		Map<String, Object> map = new HashMap<>();
		map.put("orderNo", orderInfoVo.getTradeNo());
		return Result.ok(map);
	}

	@GetMapping("getOrderInfo/{orderNo}")
	public Result<OrderInfo> getOrderInfo(@PathVariable String orderNo){
		OrderInfo orderInfo = this.orderInfoService.getOrderInfo(orderNo);
		return Result.ok(orderInfo);
	}

	@GuiGuLogin
	@GetMapping("findUserPage/{page}/{limit}")
	public Result<Page<OrderInfo>> getOrderPage(@PathVariable Integer page, @PathVariable Integer limit){
		Page<OrderInfo> orderPage = this.orderInfoService.findOrderPage(page, limit);
		return Result.ok(orderPage);
	}
}
