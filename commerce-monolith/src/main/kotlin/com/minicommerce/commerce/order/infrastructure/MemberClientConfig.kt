package com.minicommerce.commerce.order.infrastructure

import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.client.SimpleClientHttpRequestFactory
import org.springframework.web.client.RestClient
import java.time.Duration

@Configuration
class MemberClientConfig {

    // Static address on purpose: service discovery comes in a later phase.
    @Bean
    fun memberRestClient(
        @Value("\${member-service.base-url}") baseUrl: String,
        @Value("\${member-service.connect-timeout}") connectTimeout: Duration,
        @Value("\${member-service.read-timeout}") readTimeout: Duration,
    ): RestClient {
        val requestFactory = SimpleClientHttpRequestFactory().apply {
            setConnectTimeout(connectTimeout)
            setReadTimeout(readTimeout)
        }

        return RestClient.builder()
            .baseUrl(baseUrl)
            .requestFactory(requestFactory)
            .build()
    }
}
