export const isUpiId = (text) => /^[a-z0-9._-]{2,}@[a-z][a-z0-9]+$/i.test(text.trim());
export const UPI_HELP = 'Enter the UPI ID to send your refund to, like name@bank.';
