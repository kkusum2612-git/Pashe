export type BloodGroup = 'UNKNOWN' | 'A+' | 'A-' | 'B+' | 'B-' | 'AB+' | 'AB-' | 'O+' | 'O-';
export interface PassportInput {
  bloodGroup: BloodGroup;
  allergies: string;
  medicalConditions: string;
  currentMedicines: string;
  emergencyContacts: string;
}
export interface HealthPassport extends PassportInput {
  updatedAt: string;
}
export interface PassportOwnerView {
  passport: HealthPassport;
  tokenActive: boolean;
  token: string | null;
}
