package com.minicommerce.commerce.order.application

import com.minicommerce.commerce.order.domain.InvalidOrderQuantityException
import com.minicommerce.commerce.order.domain.Order
import com.minicommerce.commerce.order.domain.OrderItem
import com.minicommerce.commerce.order.domain.OrderNotFoundException
import com.minicommerce.commerce.order.dto.CreateOrderRequest
import com.minicommerce.commerce.order.dto.OrderResponse
import com.minicommerce.commerce.order.dto.OrderSummaryResponse
import com.minicommerce.commerce.order.infrastructure.MemberClient
import com.minicommerce.commerce.order.infrastructure.OrderRepository
import com.minicommerce.commerce.product.domain.ProductNotFoundException
import com.minicommerce.commerce.product.infrastructure.ProductRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionTemplate

@Service
class OrderService(
    private val orderRepository: OrderRepository,
    private val memberClient: MemberClient,
    private val productRepository: ProductRepository,
    private val transactionTemplate: TransactionTemplate,
) {

    // Not @Transactional on purpose. The remote member check runs first, with no DB transaction open,
    // so a slow member-service does not hold a DB connection. It could not join our transaction anyway:
    // a local rollback cannot undo anything in member-service.
    fun create(request: CreateOrderRequest): OrderResponse {
        memberClient.verifyMemberExists(request.memberId)

        return checkNotNull(transactionTemplate.execute { createOrder(request) })
    }

    private fun createOrder(request: CreateOrderRequest): OrderResponse {
        val orderItems = request.items.map { itemRequest ->
            if (itemRequest.quantity <= 0) {
                throw InvalidOrderQuantityException()
            }

            val product = productRepository.findById(itemRequest.productId)
                .orElseThrow { ProductNotFoundException() }

            product.decreaseStock(itemRequest.quantity)

            OrderItem(
                productId = product.id,
                productName = product.name,
                orderPrice = product.price,
                quantity = itemRequest.quantity,
            )
        }

        val order = orderRepository.save(
            Order(
                memberId = request.memberId,
                items = orderItems,
            ),
        )

        return OrderResponse.from(order)
    }

    @Transactional(readOnly = true)
    fun findById(orderId: Long): OrderResponse {
        val order = orderRepository.findById(orderId)
            .orElseThrow { OrderNotFoundException() }

        return OrderResponse.from(order)
    }

    // Same reason as create(): check the member before any DB work. The repository query runs in its own read transaction.
    fun findAllByMemberId(memberId: Long): List<OrderSummaryResponse> {
        memberClient.verifyMemberExists(memberId)

        return orderRepository.findAllByMemberIdOrderByIdAsc(memberId)
            .map(OrderSummaryResponse::from)
    }
}
