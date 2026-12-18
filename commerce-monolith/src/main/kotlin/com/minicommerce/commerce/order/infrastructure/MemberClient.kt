package com.minicommerce.commerce.order.infrastructure

import com.minicommerce.commerce.order.domain.MemberNotFoundException
import com.minicommerce.commerce.order.domain.MemberServiceUnavailableException
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.stereotype.Component
import org.springframework.web.client.HttpClientErrorException
import org.springframework.web.client.RestClient
import org.springframework.web.client.RestClientException

/**
 * Asks member-service over HTTP whether a member exists.
 * This replaced the in-process MemberRepository.existsById() call when Member was extracted.
 */
@Component
class MemberClient(
    @Qualifier("memberRestClient") private val restClient: RestClient,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    fun verifyMemberExists(memberId: Long) {
        try {
            restClient.get()
                .uri("/api/v1/members/{memberId}", memberId)
                .retrieve()
                .toBodilessEntity()
        } catch (exception: HttpClientErrorException.NotFound) {
            throw MemberNotFoundException()
        } catch (exception: RestClientException) {
            // Connection refused, timeout or upstream 5xx: "unknown", never "not found".
            log.warn("member-service call failed. memberId={}, cause={}", memberId, exception.toString())
            throw MemberServiceUnavailableException(exception)
        }
    }
}
