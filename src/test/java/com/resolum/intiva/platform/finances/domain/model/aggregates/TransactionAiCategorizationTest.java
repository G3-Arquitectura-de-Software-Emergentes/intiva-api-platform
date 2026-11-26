package com.resolum.intiva.platform.finances.domain.model.aggregates;

import static org.junit.jupiter.api.Assertions.*;

import com.resolum.intiva.platform.finances.domain.model.commands.RegisterTransactionCommand;
import com.resolum.intiva.platform.shared.domain.valueobjects.*;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class TransactionAiCategorizationTest {
    private RegisterTransactionCommand command(TransactionTypes type, boolean ai) {
        return new RegisterTransactionCommand(new Money(new BigDecimal("8.50"), CurrencyCodes.PEN), "Compra",
            1L, new FinancialAccountId(2L), new UserId(1L), type, new CategoryId(3L),
            OwnerTypes.INDIVIDUAL, "test-operation", null, null, ai);
    }

    @Test
    void onlyAnExpenseCanRecordAnAcceptedAiCategory() {
        assertTrue(new Transaction(command(TransactionTypes.EXPENSE, true)).isAiCategorized());
        assertFalse(new Transaction(command(TransactionTypes.INCOME, true)).isAiCategorized());
    }

    @Test
    void historicalRowsAndManualCategoryChangesAreManual() {
        var transaction = new Transaction(command(TransactionTypes.EXPENSE, true));
        transaction.editCategory(new CategoryId(4L));
        assertFalse(transaction.isAiCategorized());
        transaction.setAiCategorized(null);
        assertFalse(transaction.isAiCategorized());
    }
}
