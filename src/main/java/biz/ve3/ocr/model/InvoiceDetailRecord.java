package biz.ve3.ocr.model;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import java.util.List;

public record InvoiceDetailRecord(
        @JsonPropertyDescription("Invoice number or reference code printed on the invoice, e.g. INV-2024-001")
        String invoiceNumber,

        @JsonPropertyDescription("Invoice issue date as printed, e.g. 2024-05-12 or 12/05/2024")
        String invoiceDate,

        @JsonPropertyDescription("Payment due date as printed, e.g. 2024-06-12")
        String dueDate,

        @JsonPropertyDescription("Good receiver note number (GRN No) number or reference if present, This is a hand-written number within a rubber seal")
        String grnNumber,

        @JsonPropertyDescription("Purchase Order (PO) number or reference if present")
        String poNumber,

        @JsonPropertyDescription("Full company or merchant name of the supplier/seller")
        String supplierName,

        @JsonPropertyDescription("Full physical address of the supplier/vendor")
        String supplierAddress,

        @JsonPropertyDescription("Supplier's Tax ID, VAT, TIN, or Business Registration Number")
        String supplierTaxId,

//        @JsonPropertyDescription("Supplier contact phone number")
//        String supplierPhone,

//        @JsonPropertyDescription("Supplier contact email address")
//        String supplierEmail,

        @JsonPropertyDescription("Full name of the customer, client, or buyer")
        String customerName,

        @JsonPropertyDescription("Billing or shipping address of the customer")
        String customerAddress,

        @JsonPropertyDescription("Customer's Tax ID, VAT, or TIN if present")
        String customerTaxId,

        @JsonPropertyDescription("Subtotal or net taxable amount before taxes and discounts")
        String subtotal,

        @JsonPropertyDescription("Tax or VAT percentage rate (e.g. 15%, 18%)")
        String taxRate,

        @JsonPropertyDescription("Total tax or VAT amount charged")
        String taxAmount,

        @JsonPropertyDescription("Total discount or rebate amount if applicable")
        String discountAmount,

        @JsonPropertyDescription("Shipping, handling, or delivery fee if applicable")
        String shippingAmount,

        @JsonPropertyDescription("Final grand total or net payable amount")
        String totalAmount,

        @JsonPropertyDescription("Currency code or symbol, e.g. USD, LKR, EUR, GBP, $")
        String currency,

//        @JsonPropertyDescription("Payment terms, e.g. Net 30, Due upon receipt, Cash on Delivery")
//        String paymentTerms,

//        @JsonPropertyDescription("Payment method, e.g. Bank Transfer, Credit Card, Cash, Cheque")
//        String paymentMethod,

//        @JsonPropertyDescription("Bank account number, IBAN, or account details for payment")
//        String bankAccountNumber,

//        @JsonPropertyDescription("Bank name, branch, or SWIFT/BIC code")
//        String bankName,

        @JsonPropertyDescription("List of line items or products/services purchased with quantity and price")
        List<String> lineItems
) {}
