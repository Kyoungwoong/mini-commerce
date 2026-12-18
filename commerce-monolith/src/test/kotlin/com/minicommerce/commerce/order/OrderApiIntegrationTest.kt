package com.minicommerce.commerce.order

import com.minicommerce.commerce.order.domain.MemberNotFoundException
import com.minicommerce.commerce.order.domain.MemberServiceUnavailableException
import com.minicommerce.commerce.order.infrastructure.MemberClient
import com.minicommerce.commerce.order.infrastructure.OrderRepository
import com.minicommerce.commerce.product.domain.Product
import com.minicommerce.commerce.product.infrastructure.ProductRepository
import org.hamcrest.Matchers.`is`
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.BDDMockito.willAnswer
import org.mockito.BDDMockito.willThrow
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.http.MediaType
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import org.springframework.transaction.support.TransactionSynchronizationManager
import org.springframework.web.client.ResourceAccessException
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OrderApiIntegrationTest(
    @Autowired private val mockMvc: MockMvc,
    @Autowired private val orderRepository: OrderRepository,
    @Autowired private val productRepository: ProductRepository,
) {

    // member-service is a separate process now. These tests replace the HTTP client;
    // MemberClientTest covers the real HTTP mapping.
    @MockitoBean
    private lateinit var memberClient: MemberClient

    @BeforeEach
    fun setUp() {
        orderRepository.deleteAll()
        productRepository.deleteAll()
    }

    @Test
    fun `creates order`() {
        val product = saveProduct(stockQuantity = 10)

        mockMvc.post("/api/v1/orders") {
            contentType = MediaType.APPLICATION_JSON
            content = createOrderRequest(MEMBER_ID, product.id, quantity = 2)
        }.andExpect {
            status { isOk() }
            jsonPath("$.success", `is`(true))
            jsonPath("$.data.memberId", `is`(MEMBER_ID.toInt()))
            jsonPath("$.data.status", `is`("CREATED"))
            jsonPath("$.data.totalPrice", `is`(60000))
            jsonPath("$.data.items[0].productId", `is`(product.id.toInt()))
            jsonPath("$.data.items[0].productName", `is`("Keyboard"))
            jsonPath("$.data.items[0].orderPrice", `is`(30000))
            jsonPath("$.data.items[0].quantity", `is`(2))
        }
    }

    @Test
    fun `finds order detail`() {
        val product = saveProduct(stockQuantity = 10)
        val orderId = createOrder(MEMBER_ID, product.id, quantity = 2)

        mockMvc.get("/api/v1/orders/$orderId")
            .andExpect {
                status { isOk() }
                jsonPath("$.success", `is`(true))
                jsonPath("$.data.orderId", `is`(orderId.toInt()))
                jsonPath("$.data.memberId", `is`(MEMBER_ID.toInt()))
                jsonPath("$.data.totalPrice", `is`(60000))
                jsonPath("$.data.items[0].productName", `is`("Keyboard"))
                jsonPath("$.data.items[0].orderPrice", `is`(30000))
            }
    }

    @Test
    fun `lists orders by member`() {
        val product = saveProduct(stockQuantity = 10)
        val orderId = createOrder(MEMBER_ID, product.id, quantity = 2)

        mockMvc.get("/api/v1/orders") {
            param("memberId", MEMBER_ID.toString())
        }.andExpect {
            status { isOk() }
            jsonPath("$.success", `is`(true))
            jsonPath("$.data[0].orderId", `is`(orderId.toInt()))
            jsonPath("$.data[0].memberId", `is`(MEMBER_ID.toInt()))
            jsonPath("$.data[0].status", `is`("CREATED"))
            jsonPath("$.data[0].totalPrice", `is`(60000))
        }
    }

    @Test
    fun `creating order with missing member returns error`() {
        val product = saveProduct(stockQuantity = 10)
        willThrow(MemberNotFoundException()).given(memberClient).verifyMemberExists(MISSING_MEMBER_ID)

        mockMvc.post("/api/v1/orders") {
            contentType = MediaType.APPLICATION_JSON
            content = createOrderRequest(memberId = MISSING_MEMBER_ID, productId = product.id, quantity = 2)
        }.andExpect {
            status { isNotFound() }
            jsonPath("$.success", `is`(false))
            jsonPath("$.error.code", `is`("MEMBER_NOT_FOUND"))
        }
    }

    @Test
    fun `creating order while member service is down returns 503 and changes nothing`() {
        val product = saveProduct(stockQuantity = 10)
        willThrow(MemberServiceUnavailableException(ResourceAccessException("Connection refused")))
            .given(memberClient).verifyMemberExists(MEMBER_ID)

        mockMvc.post("/api/v1/orders") {
            contentType = MediaType.APPLICATION_JSON
            content = createOrderRequest(MEMBER_ID, product.id, quantity = 2)
        }.andExpect {
            status { isServiceUnavailable() }
            jsonPath("$.success", `is`(false))
            jsonPath("$.error.code", `is`("MEMBER_SERVICE_UNAVAILABLE"))
        }

        assertTrue(orderRepository.findAll().isEmpty())
        assertEquals(10, productRepository.findById(product.id).orElseThrow().stockQuantity)
    }

    @Test
    fun `member check runs before the order DB transaction starts`() {
        val product = saveProduct(stockQuantity = 10)
        var transactionActiveDuringMemberCheck: Boolean? = null
        willAnswer {
            transactionActiveDuringMemberCheck = TransactionSynchronizationManager.isActualTransactionActive()
            null
        }.given(memberClient).verifyMemberExists(MEMBER_ID)

        createOrder(MEMBER_ID, product.id, quantity = 2)

        assertEquals(false, transactionActiveDuringMemberCheck)
    }

    @Test
    fun `listing orders while member service is down returns 503`() {
        willThrow(MemberServiceUnavailableException(ResourceAccessException("Read timed out")))
            .given(memberClient).verifyMemberExists(MEMBER_ID)

        mockMvc.get("/api/v1/orders") {
            param("memberId", MEMBER_ID.toString())
        }.andExpect {
            status { isServiceUnavailable() }
            jsonPath("$.error.code", `is`("MEMBER_SERVICE_UNAVAILABLE"))
        }
    }

    @Test
    fun `creating order with missing product returns error`() {
        mockMvc.post("/api/v1/orders") {
            contentType = MediaType.APPLICATION_JSON
            content = createOrderRequest(memberId = MEMBER_ID, productId = 999999, quantity = 2)
        }.andExpect {
            status { isNotFound() }
            jsonPath("$.success", `is`(false))
            jsonPath("$.error.code", `is`("PRODUCT_NOT_FOUND"))
        }
    }

    @Test
    fun `creating order with insufficient stock returns error`() {
        val product = saveProduct(stockQuantity = 1)

        mockMvc.post("/api/v1/orders") {
            contentType = MediaType.APPLICATION_JSON
            content = createOrderRequest(MEMBER_ID, product.id, quantity = 2)
        }.andExpect {
            status { isBadRequest() }
            jsonPath("$.success", `is`(false))
            jsonPath("$.error.code", `is`("INSUFFICIENT_PRODUCT_STOCK"))
        }
    }

    @Test
    fun `creating order decreases product stock`() {
        val product = saveProduct(stockQuantity = 10)

        createOrder(MEMBER_ID, product.id, quantity = 2)

        val updatedProduct = productRepository.findById(product.id).orElseThrow()
        assertEquals(8, updatedProduct.stockQuantity)
    }

    private fun saveProduct(stockQuantity: Int): Product = productRepository.save(
        Product(
            name = "Keyboard",
            price = 30000,
            stockQuantity = stockQuantity,
        ),
    )

    private fun createOrder(memberId: Long, productId: Long, quantity: Int): Long {
        val responseBody = mockMvc.post("/api/v1/orders") {
            contentType = MediaType.APPLICATION_JSON
            content = createOrderRequest(memberId, productId, quantity)
        }.andReturn().response.getContentAsString()

        return Regex(""""orderId":(\d+)""")
            .find(responseBody)
            ?.groupValues
            ?.get(1)
            ?.toLong()
            ?: error("orderId was not returned")
    }

    private fun createOrderRequest(memberId: Long, productId: Long, quantity: Int): String = """
        {
          "memberId": $memberId,
          "items": [
            {
              "productId": $productId,
              "quantity": $quantity
            }
          ]
        }
    """.trimIndent()

    companion object {
        private const val MEMBER_ID = 1L
        private const val MISSING_MEMBER_ID = 999999L
    }
}
