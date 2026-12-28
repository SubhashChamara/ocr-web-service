package biz.ve3.ocr.model;

import java.util.List;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;

public record VehicleDetailRecord(
        String registrationNo,
        String chassisNo,
        String engineNo,
        String cylinderCapacity,
        String classOfVehicle,
        String taxationClass,
        String fuelType,
        String provinceOfRegistration,
        String dateOfRegistration,

        @JsonPropertyDescription("Full name of the current owner ONLY. Exclude address completely. Output in UPPERCASE.")
        String currentOwner,

        @JsonPropertyDescription("Full address of the current owner printed below/next to the name in the C.OWNER section. Include street, city, and postal code if present.")
        String currentOwnerAddress,

        String absoluteOwner,
        List<String> previousOwners,
        String make,
        String model,
        String color,
        String yearOfManufacture,
        String countryOfOrigin,
        String wheelBase,
        String seatCapacity,
        String grossWeight,
        String unladenWeight,
        String bodyType,
        String overHangBack,
        String frontTyreSize,
        String rearTyreSize,
        String length,
        String width,
        String height,
        String printedDate


//        String bookCondition,
//        String stateWhereRegistered,
//        String manufactureDescription,
//        String frontRimSize,
//        String rearRimSize,
//        String frontTyreSingleOrDual,
//        String rearTyreSingleOrDual
) {}