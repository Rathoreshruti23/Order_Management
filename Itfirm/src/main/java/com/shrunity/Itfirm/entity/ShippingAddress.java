package com.shrunity.Itfirm.entity;

import jakarta.persistence.Embeddable;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Embeddable
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ShippingAddress {

    @NotBlank(message = "Enter the recipient name.")
    @Size(max = 255)
    private String fullName;

    @NotNull(message = "Enter a 10-digit mobile number.")
    @Pattern(regexp = "\\s*(\\d\\s*){10}", message = "Enter a 10-digit mobile number.")
    @Size(max = 30)
    private String phone;

    @NotBlank(message = "Enter the street address.")
    @Size(max = 255)
    private String line1;

    @NotBlank(message = "Enter the city.")
    @Size(max = 255)
    private String city;

    @NotBlank(message = "Enter the state.")
    @Size(max = 255)
    private String state;

    @NotNull(message = "Enter a 6-digit PIN code.")
    @Pattern(regexp = "\\s*\\d{6}\\s*", message = "Enter a 6-digit PIN code.")
    @Size(max = 30)
    private String pincode;
}
