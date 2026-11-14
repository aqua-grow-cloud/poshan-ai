package com.poshanai.catalogue;

import com.poshanai.identity.AccountView;
import com.poshanai.platform.OperationNotAllowedException;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Who may change the catalogue: the platform operator, and nobody else. */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class CatalogueAccessService {

    public void requireOperator(AccountView caller) {
        if (!caller.operator()) {
            throw new OperationNotAllowedException("Only the platform operator can do this.");
        }
    }
}
