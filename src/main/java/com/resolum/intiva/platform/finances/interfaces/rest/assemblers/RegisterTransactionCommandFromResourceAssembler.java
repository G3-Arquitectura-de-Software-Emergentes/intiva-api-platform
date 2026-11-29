package com.resolum.intiva.platform.finances.interfaces.rest.assemblers;

import com.resolum.intiva.platform.finances.domain.model.commands.RegisterTransactionCommand;
import com.resolum.intiva.platform.shared.domain.valueobjects.TransactionTypes;
import com.resolum.intiva.platform.finances.interfaces.rest.resources.requests.RegisterTransactionResource;
import com.resolum.intiva.platform.shared.domain.valueobjects.*;

/**
 * RegisterTransactionCommandFromResourceAssembler is a utility class that provides a method to convert a RegisterTransactionResource, which represents the data received from the REST API when registering a new transaction, into a RegisterTransactionCommand, which is used in the application layer to process the registration of the transaction. This assembler takes care of mapping the fields from the resource to the command, performing necessary transformations such as converting string representations of amounts to BigDecimal and mapping string representations of transaction types to their corresponding enum values.
 */
public class RegisterTransactionCommandFromResourceAssembler {

    /**
     * Converts a RegisterTransactionResource into a RegisterTransactionCommand. This method takes the data from the resource, performs necessary
     * transformations (such as converting the amount to a BigDecimal and mapping the transaction type to the corresponding enum), and constructs a new RegisterTransactionCommand that can be used in the application layer to register a new transaction.
     * @param resource The RegisterTransactionResource containing the data for the transaction to be registered. It includes fields such as amount, currency code, description, owner ID, financial account ID, actor user ID, transaction type, and category ID.
     * @return A RegisterTransactionCommand constructed from the provided resource, ready to be used in the application layer for processing the transaction registration. The command will contain all necessary information extracted and transformed from the resource to facilitate the registration of a new transaction in the system.
     */
    public static RegisterTransactionCommand toCommandFromResource(RegisterTransactionResource resource, Long ownerId) {
        return toCommandFromResource(resource, ownerId, null);
    }

    /**
     * Converts a RegisterTransactionResource into a RegisterTransactionCommand using the owner user id from the body.
     *
     * @param resource The RegisterTransactionResource containing the data for the transaction to be registered.
     * @param idempotencyKey Optional idempotency key received from the request header.
     * @return A RegisterTransactionCommand ready to be handled by the application layer.
     */
    public static RegisterTransactionCommand toCommandFromResource(RegisterTransactionResource resource, String idempotencyKey) {
        return toCommandFromResource(resource, resource.userId(), idempotencyKey);
    }

    /**
     * Converts a RegisterTransactionResource into a RegisterTransactionCommand using an optional idempotency key
     * provided through the HTTP Idempotency-Key header.
     *
     * @param resource The RegisterTransactionResource containing the data for the transaction to be registered.
     * @param ownerId The owner identifier resolved from the request path.
     * @param idempotencyKey Optional idempotency key received from the request header.
     * @return A RegisterTransactionCommand ready to be handled by the application layer.
     */
    public static RegisterTransactionCommand toCommandFromResource(RegisterTransactionResource resource, Long ownerId, String idempotencyKey) {
        var amount = resource.amount();
        var currencyCode = CurrencyCodes.fromString(resource.currencyCode());
        var money = new Money(amount, currencyCode);

        var financialAccountId = new FinancialAccountId(resource.financialAccountId());
        var performedByUserId = new UserId(resource.performedByUserId());
        var categoryId = new CategoryId(resource.categoryId());

        var transactionType = TransactionTypes.valueOf(resource.transactionType());

        var ownerType = OwnerTypes.valueOf(resource.ownerType());
        var clientOperationId = idempotencyKey == null || idempotencyKey.isBlank()
                ? resource.clientOperationId()
                : idempotencyKey;

        return new RegisterTransactionCommand(
                money,
                resource.description(),
                ownerId,
                financialAccountId,
                performedByUserId,
                transactionType,
                categoryId,
                ownerType,
                clientOperationId,
                resource.baseAccountVersion(),
                resource.occurredAt(),
                Boolean.TRUE.equals(resource.aiCategorized())
        );
    }
}
