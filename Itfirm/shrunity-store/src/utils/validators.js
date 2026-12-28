import { isUploadedImage } from './images';

const EMAIL_RE = /^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/;

export const isEmail = (v) => EMAIL_RE.test((v || '').trim());

export function validateEmail(v) {
  if (!v?.trim()) return 'Enter your email address.';
  if (!isEmail(v)) return 'Enter a valid email address, like name@example.com.';
  return '';
}

export function validatePassword(v) {
  if (!v) return 'Enter a password.';
  if (v.length < 8) return 'Use at least 8 characters.';
  if (!/[A-Za-z]/.test(v) || !/\d/.test(v)) return 'Include at least one letter and one number.';
  if (new TextEncoder().encode(v).length > 72) return 'Use at most 72 characters.';
  return '';
}

export function validateNewPassword({ password, confirmPassword }) {
  const errors = {};
  const pwError = validatePassword(password);
  if (pwError) errors.password = pwError;
  if (!confirmPassword) errors.confirmPassword = 'Re-enter your password.';
  else if (confirmPassword !== password) errors.confirmPassword = 'Passwords do not match.';
  return errors;
}

export function validateSignUp({ fullName, email, password, confirmPassword, terms }) {
  const errors = {};
  if (!fullName?.trim() || fullName.trim().length < 2) errors.fullName = 'Enter your full name.';
  const emailError = validateEmail(email);
  if (emailError) errors.email = emailError;
  Object.assign(errors, validateNewPassword({ password, confirmPassword }));
  if (!terms) errors.terms = 'Accept the terms to create an account.';
  return errors;
}

export function validateSignIn({ email, password }) {
  const errors = {};
  const emailError = validateEmail(email);
  if (emailError) errors.email = emailError;
  if (!password) errors.password = 'Enter your password.';
  return errors;
}

export function validateAddress(a) {
  const errors = {};
  if (!a.fullName?.trim()) errors.fullName = 'Enter the recipient name.';
  if (!/^\d{10}$/.test((a.phone || '').replace(/\s/g, ''))) errors.phone = 'Enter a 10-digit mobile number.';
  if (!a.line1?.trim()) errors.line1 = 'Enter the street address.';
  if (!a.city?.trim()) errors.city = 'Enter the city.';
  if (!a.state?.trim()) errors.state = 'Enter the state.';
  if (!/^\d{6}$/.test((a.pincode || '').trim())) errors.pincode = 'Enter a 6-digit PIN code.';
  return errors;
}

export const isStockNumber = (v) => /^\d{1,6}$/.test(v.trim()) && Number(v) <= 100000;

// stockValues: the text typed for each size and colour. stockRequired: false lets an untracked product stay untracked.
export function validateProduct(p) {
  const errors = {};
  const whole = (v) => /^\d+$/.test(v.trim());
  if (!p.name.trim()) errors.name = 'Enter a product name.';
  if (!p.category) errors.category = 'Choose a category.';
  if (!whole(p.price) || Number(p.price) < 1 || Number(p.price) > 100000) errors.price = 'Enter a whole number from 1 to 100000.';
  if (p.salePrice.trim()) {
    if (!whole(p.salePrice) || Number(p.salePrice) < 1) errors.salePrice = 'Enter a whole number, or leave it empty.';
    else if (!errors.price && Number(p.salePrice) > Number(p.price)) errors.salePrice = "The sale price can't be higher than the price.";
  }
  if (!p.description.trim()) errors.description = 'Enter a description.';
  // p.photo: a chosen photo, uploaded when the product is saved
  if (!p.photo && !p.image.trim()) errors.image = 'Choose a photo.';
  else if (!p.photo && !isUploadedImage(p.image) && !/^https?:\/\/\S+$/.test(p.image.trim())) errors.image = 'The image address needs to start with https://.';
  if (!p.sizes.length) errors.sizes = 'Choose at least one size.';
  const names = p.colors.map((c) => c.name.trim().toLowerCase());
  if (names.some((n) => !n)) errors.colors = 'Enter a name for every colour.';
  else if (new Set(names).size < names.length) errors.colors = 'Each colour needs a different name.';
  if ((p.stockRequired || p.stockValues.some(Boolean)) && !p.stockValues.every(isStockNumber)) {
    errors.stock = 'Enter a whole number in every box, up to 100000. Use 0 if you have none.';
  }
  return errors;
}
