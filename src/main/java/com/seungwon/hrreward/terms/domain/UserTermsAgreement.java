package com.seungwon.hrreward.terms.domain;

import com.seungwon.hrreward.user.domain.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

// "누가 어떤 약관 버전에 언제 동의했나" 한 건. 버전마다 행이 쌓여 이력이 남는다
@Getter
@Entity
@Table(name = "user_terms_agreements")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class UserTermsAgreement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "terms_id", nullable = false)
    private Terms terms;

    @Column(name = "agreed_at", nullable = false, updatable = false)
    private LocalDateTime agreedAt;

    private UserTermsAgreement(User user, Terms terms, LocalDateTime agreedAt) {
        this.user = user;
        this.terms = terms;
        this.agreedAt = agreedAt;
    }

    public static UserTermsAgreement agree(User user, Terms terms, LocalDateTime agreedAt) {
        return new UserTermsAgreement(user, terms, agreedAt);
    }
}
