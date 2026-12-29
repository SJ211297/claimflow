package com.claimflow.claim.infrastructure.persistence;

import java.util.Optional;

import org.springframework.stereotype.Repository;

import com.claimflow.claim.domain.Customer;
import com.claimflow.common.crypto.PersonalDataCipher;

/** 주민번호의 암호화와 복호화를 여기서만 한다. 바깥은 암호문을, DB는 원본을 볼 일이 없다. */
@Repository
public class CustomerRepository {

    private final CustomerMapper customerMapper;
    private final PersonalDataCipher cipher;

    public CustomerRepository(CustomerMapper customerMapper, PersonalDataCipher cipher) {
        this.customerMapper = customerMapper;
        this.cipher = cipher;
    }

    public Optional<Customer> findByPolicyId(Long policyId) {
        return customerMapper.findByPolicyId(policyId).map(this::toDomain);
    }

    public void fillRrnIfAbsent(String phone, String rrn) {
        customerMapper.fillRrnIfAbsent(phone, cipher.encrypt(rrn));
    }

    private Customer toDomain(CustomerRow row) {
        String rrn = row.rrnEncrypted() == null ? null : cipher.decrypt(row.rrnEncrypted());
        return new Customer(row.id(), row.name(), rrn, row.phone());
    }
}
