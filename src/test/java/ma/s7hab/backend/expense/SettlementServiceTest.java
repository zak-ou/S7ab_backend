package ma.s7hab.backend.expense;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import ma.s7hab.backend.user.User;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.server.ResponseStatusException;

import static ma.s7hab.backend.expense.HouseholdMember.MembershipStatus.ACTIVE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class SettlementServiceTest {

    @Test
    void repaymentAboveEligibleDebtDoesNotChangeSharesOrRecordAPayment() {
        var access = mock(HouseholdAccess.class);
        var members = mock(HouseholdMemberRepository.class);
        var shares = mock(ExpenseShareRepository.class);
        var settlements = mock(SettlementRepository.class);
        var service = new SettlementService(access, members, shares, settlements, Clock.systemUTC(), mock(ApplicationEventPublisher.class));
        var payer = mock(User.class);
        var receiver = mock(User.class);
        var payerMembership = mock(HouseholdMember.class);
        var receiverMembership = mock(HouseholdMember.class);
        var share = mock(ExpenseShare.class);
        var householdId = UUID.randomUUID();
        var payerId = UUID.randomUUID();
        var receiverId = UUID.randomUUID();
        var membershipId = UUID.randomUUID();
        var date = LocalDate.parse("2025-02-01");
        var principal = Jwt.withTokenValue("token").header("alg", "HS256").subject(payerId.toString()).build();
        when(payer.getId()).thenReturn(payerId);
        when(receiver.getStatus()).thenReturn(User.Status.ACTIVE);
        when(payerMembership.id()).thenReturn(membershipId);
        when(receiverMembership.user()).thenReturn(receiver);
        when(access.actor(principal)).thenReturn(payer);
        when(access.lockForWrite(householdId, payer)).thenReturn(payerMembership);
        when(members.findByHousehold_IdAndUser_IdAndStatus(householdId, receiverId, ACTIVE))
                .thenReturn(Optional.of(receiverMembership));
        when(shares.findOutstanding(householdId, membershipId, receiverId, date)).thenReturn(List.of(share));
        when(share.outstanding()).thenReturn(new BigDecimal("12.00"));

        var error = assertThrows(ResponseStatusException.class, () -> service.record(principal, householdId,
                new ExpenseDtos.RecordSettlement(receiverId, new BigDecimal("12.01"), date, null)));

        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        verify(share).outstanding();
        verifyNoMoreInteractions(share);
        verifyNoInteractions(settlements);
    }
}
