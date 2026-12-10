package com.minicommerce.commerce.order.domain

sealed class OrderException(
    val errorCode: OrderErrorCode,
    cause: Throwable? = null,
) : RuntimeException(errorCode.message, cause)

class OrderNotFoundException : OrderException(OrderErrorCode.ORDER_NOT_FOUND)

class InvalidOrderQuantityException : OrderException(OrderErrorCode.INVALID_ORDER_QUANTITY)

class OrderNotPayableException : OrderException(OrderErrorCode.ORDER_NOT_PAYABLE)

// member-service answered 404: the member really does not exist.
class MemberNotFoundException : OrderException(OrderErrorCode.MEMBER_NOT_FOUND)

// member-service could not answer (down, timeout, 5xx). We do not know whether the member exists.
class MemberServiceUnavailableException(cause: Throwable) :
    OrderException(OrderErrorCode.MEMBER_SERVICE_UNAVAILABLE, cause)
