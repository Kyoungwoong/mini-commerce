package com.minicommerce.commerce.common.error

import com.minicommerce.commerce.order.domain.InvalidOrderQuantityException
import com.minicommerce.commerce.order.domain.MemberNotFoundException
import com.minicommerce.commerce.order.domain.MemberServiceUnavailableException
import com.minicommerce.commerce.order.domain.OrderException
import com.minicommerce.commerce.order.domain.OrderNotFoundException
import com.minicommerce.commerce.order.domain.OrderNotPayableException
import com.minicommerce.commerce.payment.domain.PaymentException
import com.minicommerce.commerce.payment.domain.PaymentNotFoundException
import com.minicommerce.commerce.product.domain.InsufficientProductStockException
import com.minicommerce.commerce.product.domain.ProductException
import com.minicommerce.commerce.product.domain.ProductNotFoundException
import com.minicommerce.common.response.ApiResponse
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.MethodArgumentNotValidException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice

@RestControllerAdvice
class GlobalExceptionHandler {

    @ExceptionHandler(MemberNotFoundException::class)
    fun handleMemberNotFound(exception: MemberNotFoundException): ResponseEntity<ApiResponse<Nothing>> =
        handleOrderException(exception, HttpStatus.NOT_FOUND)

    @ExceptionHandler(MemberServiceUnavailableException::class)
    fun handleMemberServiceUnavailable(exception: MemberServiceUnavailableException): ResponseEntity<ApiResponse<Nothing>> =
        handleOrderException(exception, HttpStatus.SERVICE_UNAVAILABLE)

    @ExceptionHandler(ProductNotFoundException::class)
    fun handleProductNotFound(exception: ProductNotFoundException): ResponseEntity<ApiResponse<Nothing>> =
        handleProductException(exception, HttpStatus.NOT_FOUND)

    @ExceptionHandler(InsufficientProductStockException::class)
    fun handleInsufficientProductStock(exception: InsufficientProductStockException): ResponseEntity<ApiResponse<Nothing>> =
        handleProductException(exception, HttpStatus.BAD_REQUEST)

    @ExceptionHandler(OrderNotFoundException::class)
    fun handleOrderNotFound(exception: OrderNotFoundException): ResponseEntity<ApiResponse<Nothing>> =
        handleOrderException(exception, HttpStatus.NOT_FOUND)

    @ExceptionHandler(InvalidOrderQuantityException::class)
    fun handleInvalidOrderQuantity(exception: InvalidOrderQuantityException): ResponseEntity<ApiResponse<Nothing>> =
        handleOrderException(exception, HttpStatus.BAD_REQUEST)

    @ExceptionHandler(OrderNotPayableException::class)
    fun handleOrderNotPayable(exception: OrderNotPayableException): ResponseEntity<ApiResponse<Nothing>> =
        handleOrderException(exception, HttpStatus.BAD_REQUEST)

    @ExceptionHandler(PaymentNotFoundException::class)
    fun handlePaymentNotFound(exception: PaymentNotFoundException): ResponseEntity<ApiResponse<Nothing>> =
        handlePaymentException(exception, HttpStatus.NOT_FOUND)

    @ExceptionHandler(MethodArgumentNotValidException::class)
    fun handleInvalidRequest(): ResponseEntity<ApiResponse<Nothing>> = ResponseEntity
        .status(HttpStatus.BAD_REQUEST)
        .body(ApiResponse.failure("INVALID_REQUEST", "Request validation failed."))

    private fun handleProductException(
        exception: ProductException,
        status: HttpStatus,
    ): ResponseEntity<ApiResponse<Nothing>> = ResponseEntity
        .status(status)
        .body(ApiResponse.failure(exception.errorCode.code, exception.errorCode.message))

    private fun handleOrderException(
        exception: OrderException,
        status: HttpStatus,
    ): ResponseEntity<ApiResponse<Nothing>> = ResponseEntity
        .status(status)
        .body(ApiResponse.failure(exception.errorCode.code, exception.errorCode.message))

    private fun handlePaymentException(
        exception: PaymentException,
        status: HttpStatus,
    ): ResponseEntity<ApiResponse<Nothing>> = ResponseEntity
        .status(status)
        .body(ApiResponse.failure(exception.errorCode.code, exception.errorCode.message))
}
