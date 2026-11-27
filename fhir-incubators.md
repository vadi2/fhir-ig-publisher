# FHIR Incubator IGs Overview

As part of FHIR R6 (v6.0.0), immature resources and operations were moved out of the core specification into "incubator" Implementation Guides for further development. Incubators and their resources are listed below.

---

## Summary

| # | IG | Work Group | Resources | Profiles | Operations | Build Status |
|---|-----|------------|-----------|----------|------------|--------------|
| 1 | [admin-incubator](https://build.fhir.org/ig/HL7/admin-incubator/en/) | Patient Administration | 5 | 0 | 5 | OK (21 errs) |
| 2 | [oo-incubator](https://build.fhir.org/ig/HL7/oo-incubator/en/) | Orders and Observations | 8 | 1 | 0 | OK |
| 3 | [cg-incubator](https://build.fhir.org/ig/HL7/cg-incubator/en/) | Clinical Genomics | 2 | 0 | 0 | OK |
| 4 | [immunization-incubator](https://build.fhir.org/ig/HL7/immunization-incubator/en/) | Public Health | 2 | 0 | 0 | OK (45 errs) |
| 5 | [ebm-incubator](https://build.fhir.org/ig/HL7/ebm-incubator/en/) | Clinical Decision Support | 1 | 0 | 0 | OK |
| 6 | [api-incubator-ig](https://build.fhir.org/ig/HL7/api-incubator-ig/) | FHIR Infrastructure | 1 | 0 | 8 | OK (16 errs) |
| 7 | [capstmt](https://build.fhir.org/ig/HL7/capstmt/) | FHIR Infrastructure | 0 | 3 (+1 ext, +1 logical) | 4 | OK |
| 8 | [fhir-testing-ig](https://build.fhir.org/ig/HL7/fhir-testing-ig/en/) | FHIR Infrastructure | 3 | 1 | 0 | OK (127 errs) |
| 9 | [data-access-policies](https://build.fhir.org/ig/HL7/data-access-policies/en/) | Security | 1 | 0 (+4 ext) | 0 | OK (2 errs) |
| 10 | [txmodule-incubator](https://build.fhir.org/ig/HL7/txmodule-incubator/en/) | Terminology Infrastructure | 0 | 0 | 2 | OK (1 errs) |
| 11 | [pc-incubator](https://build.fhir.org/ig/HL7/pc-incubator/) | Patient Care | 3 | 0 | 0 | OK (33 errs) |
| 12 | [phx-incubator](https://build.fhir.org/ig/HL7/phx-incubator/) | Pharmacy | 1 | 0 | 0 | OK (3 errs) |
| 13 | [fm-incubator](https://build.fhir.org/ig/HL7/fm-incubator/en/) | Financial Management | 5 | 0 | 0 | OK (4 errs) |
| 14 | [fhir-incubators](https://build.fhir.org/ig/HL7/fhir-incubators/en/) | FHIR Management Group | 0 | 0 | 0 | OK (1 errs) |
| 15 | [sample-incubator-ig](https://build.fhir.org/ig/HL7/sample-incubator-ig/en/) | HL7 Example | 0 | 0 | 0 | OK (5 errs) |

---

## All incubated resources

| Resource | Incubator IG | Status |
|----------|-------------|--------|
| [BiologicallyDerivedProductDispense](https://build.fhir.org/ig/HL7/oo-incubator/en/StructureDefinition-BiologicallyDerivedProductDispense.html) | [oo-incubator](https://build.fhir.org/ig/HL7/oo-incubator/) | OK |
| [ChargeItem](https://build.fhir.org/ig/HL7/admin-incubator/en/StructureDefinition-ChargeItem.html) | [admin-incubator](https://build.fhir.org/ig/HL7/admin-incubator/) | OK |
| [ChargeItemDefinition](https://build.fhir.org/ig/HL7/admin-incubator/en/StructureDefinition-ChargeItemDefinition.html) | [admin-incubator](https://build.fhir.org/ig/HL7/admin-incubator/) | OK |
| [ClinicalAssessment](https://build.fhir.org/ig/HL7/pc-incubator/StructureDefinition-ClinicalAssessment.html) | [pc-incubator](https://build.fhir.org/ig/HL7/pc-incubator/) | OK |
| [ConditionDefinition](https://build.fhir.org/ig/HL7/pc-incubator/StructureDefinition-ConditionDefinition.html) | [pc-incubator](https://build.fhir.org/ig/HL7/pc-incubator/) | OK |
| [DeviceDispense](https://build.fhir.org/ig/HL7/oo-incubator/en/StructureDefinition-DeviceDispense.html) | [oo-incubator](https://build.fhir.org/ig/HL7/oo-incubator/) | OK |
| [DeviceUsage](https://build.fhir.org/ig/HL7/oo-incubator/en/StructureDefinition-DeviceUsage.html) | [oo-incubator](https://build.fhir.org/ig/HL7/oo-incubator/) | OK |
| [EncounterHistory](https://build.fhir.org/ig/HL7/admin-incubator/en/StructureDefinition-EncounterHistory.html) | [admin-incubator](https://build.fhir.org/ig/HL7/admin-incubator/) | OK |
| [EnrollmentRequest](https://build.fhir.org/ig/HL7/fm-incubator/en/StructureDefinition-EnrollmentRequest.html) | [fm-incubator](https://build.fhir.org/ig/HL7/fm-incubator/) | OK |
| [EnrollmentResponse](https://build.fhir.org/ig/HL7/fm-incubator/en/StructureDefinition-EnrollmentResponse.html) | [fm-incubator](https://build.fhir.org/ig/HL7/fm-incubator/) | OK |
| [FormularyItem](https://build.fhir.org/ig/HL7/phx-incubator/StructureDefinition-FormularyItem.html) | [phx-incubator](https://build.fhir.org/ig/HL7/phx-incubator/) | OK |
| [GenomicStudy](https://build.fhir.org/ig/HL7/cg-incubator/en/StructureDefinition-GenomicStudy.html) | [cg-incubator](https://build.fhir.org/ig/HL7/cg-incubator/) | OK |
| [GraphDefinition](https://build.fhir.org/ig/HL7/api-incubator-ig/StructureDefinition-GraphDefinition.html) | [api-incubator-ig](https://build.fhir.org/ig/HL7/api-incubator-ig/) | OK |
| [ImmunizationEvaluation](https://build.fhir.org/ig/HL7/immunization-incubator/en/StructureDefinition-ImmunizationEvaluation.html) | [immunization-incubator](https://build.fhir.org/ig/HL7/immunization-incubator/) | OK |
| [ImmunizationRecommendation](https://build.fhir.org/ig/HL7/immunization-incubator/en/StructureDefinition-ImmunizationRecommendation.html) | [immunization-incubator](https://build.fhir.org/ig/HL7/immunization-incubator/) | OK |
| [InsurancePlan](https://build.fhir.org/ig/HL7/fm-incubator/en/StructureDefinition-InsurancePlan.html) | [fm-incubator](https://build.fhir.org/ig/HL7/fm-incubator/) | OK |
| [InsuranceProduct](https://build.fhir.org/ig/HL7/fm-incubator/en/StructureDefinition-InsuranceProduct.html) | [fm-incubator](https://build.fhir.org/ig/HL7/fm-incubator/) | OK |
| [InventoryItem](https://build.fhir.org/ig/HL7/oo-incubator/en/StructureDefinition-InventoryItem.html) | [oo-incubator](https://build.fhir.org/ig/HL7/oo-incubator/) | OK |
| [InventoryReport](https://build.fhir.org/ig/HL7/oo-incubator/en/StructureDefinition-InventoryReport.html) | [oo-incubator](https://build.fhir.org/ig/HL7/oo-incubator/) | OK |
| [Invoice](https://build.fhir.org/ig/HL7/fm-incubator/en/StructureDefinition-Invoice.html) | [fm-incubator](https://build.fhir.org/ig/HL7/fm-incubator/) | OK |
| [Linkage](https://build.fhir.org/ig/HL7/pc-incubator/StructureDefinition-Linkage.html) | [pc-incubator](https://build.fhir.org/ig/HL7/pc-incubator/) | OK |
| [MolecularDefinition](https://build.fhir.org/ig/HL7/cg-incubator/en/StructureDefinition-MolecularDefinition.html) | [cg-incubator](https://build.fhir.org/ig/HL7/cg-incubator/) | OK |
| [Permission](https://build.fhir.org/ig/HL7/data-access-policies/en/StructureDefinition-Permission.html) | [data-access-policies](https://build.fhir.org/ig/HL7/data-access-policies/) | OK |
| [PersonalRelationship](https://build.fhir.org/ig/HL7/admin-incubator/en/StructureDefinition-PersonalRelationship.html) | [admin-incubator](https://build.fhir.org/ig/HL7/admin-incubator/) | OK |
| [PublicationRecord](https://build.fhir.org/ig/HL7/ebm-incubator/en/StructureDefinition-PublicationRecord.html) | [ebm-incubator](https://build.fhir.org/ig/HL7/ebm-incubator/) | OK |
| [SupplyDelivery](https://build.fhir.org/ig/HL7/oo-incubator/en/StructureDefinition-SupplyDelivery.html) | [oo-incubator](https://build.fhir.org/ig/HL7/oo-incubator/) | OK |
| [SupplyRequest](https://build.fhir.org/ig/HL7/oo-incubator/en/StructureDefinition-SupplyRequest.html) | [oo-incubator](https://build.fhir.org/ig/HL7/oo-incubator/) | OK |
| [TestPlan](https://build.fhir.org/ig/HL7/fhir-testing-ig/en/StructureDefinition-TestPlan.html) | [fhir-testing-ig](https://build.fhir.org/ig/HL7/fhir-testing-ig/) | OK |
| [TestReport](https://build.fhir.org/ig/HL7/fhir-testing-ig/en/StructureDefinition-TestReport.html) | [fhir-testing-ig](https://build.fhir.org/ig/HL7/fhir-testing-ig/) | OK |
| [TestScript](https://build.fhir.org/ig/HL7/fhir-testing-ig/en/StructureDefinition-TestScript.html) | [fhir-testing-ig](https://build.fhir.org/ig/HL7/fhir-testing-ig/) | OK |
| [Transport](https://build.fhir.org/ig/HL7/oo-incubator/en/StructureDefinition-Transport.html) | [oo-incubator](https://build.fhir.org/ig/HL7/oo-incubator/) | OK |
| [VerificationResult](https://build.fhir.org/ig/HL7/admin-incubator/en/StructureDefinition-VerificationResult.html) | [admin-incubator](https://build.fhir.org/ig/HL7/admin-incubator/) | OK |

---

## All incubated profiles

| Profile | Incubator IG | Status |
|---------|-------------|--------|
| [feature](https://build.fhir.org/ig/HL7/capstmt/StructureDefinition-feature.html) (extension on Extension) | [capstmt](https://build.fhir.org/ig/HL7/capstmt/) | OK |
| [FeatureCapabilityStatement](https://build.fhir.org/ig/HL7/capstmt/StructureDefinition-FeatureCapabilityStatement.html) (profile on CapabilityStatement) | [capstmt](https://build.fhir.org/ig/HL7/capstmt/) | OK |
| [FeatureDefinition](https://build.fhir.org/ig/HL7/capstmt/StructureDefinition-FeatureDefinition.html) (logical model) | [capstmt](https://build.fhir.org/ig/HL7/capstmt/) | OK |
| [FeatureQueryInputParameters](https://build.fhir.org/ig/HL7/capstmt/StructureDefinition-FeatureQueryInputParameters.html) (profile on Parameters) | [capstmt](https://build.fhir.org/ig/HL7/capstmt/) | OK |
| [FeatureQueryOutputParameters](https://build.fhir.org/ig/HL7/capstmt/StructureDefinition-FeatureQueryOutputParameters.html) (profile on Parameters) | [capstmt](https://build.fhir.org/ig/HL7/capstmt/) | OK |
| [medicalproductofhumanorigin](https://build.fhir.org/ig/HL7/oo-incubator/en/StructureDefinition-medicalproductofhumanorigin.html) (profile on BiologicallyDerivedProduct) | [oo-incubator](https://build.fhir.org/ig/HL7/oo-incubator/) | OK |
| [permission-from-consent](https://build.fhir.org/ig/HL7/data-access-policies/en/StructureDefinition-permission-from-consent.html) (extension on Extension) | [data-access-policies](https://build.fhir.org/ig/HL7/data-access-policies/) | OK |
| [permission-imposed-on-bundle](https://build.fhir.org/ig/HL7/data-access-policies/en/StructureDefinition-permission-imposed-on-bundle.html) (extension on Extension) | [data-access-policies](https://build.fhir.org/ig/HL7/data-access-policies/) | OK |
| [permission-K-anonymity](https://build.fhir.org/ig/HL7/data-access-policies/en/StructureDefinition-permission-K-anonymity.html) (extension on Extension) | [data-access-policies](https://build.fhir.org/ig/HL7/data-access-policies/) | OK |
| [permission-rule-expression](https://build.fhir.org/ig/HL7/data-access-policies/en/StructureDefinition-permission-rule-expression.html) (extension on Extension) | [data-access-policies](https://build.fhir.org/ig/HL7/data-access-policies/) | OK |
| [shareabletestscript](https://build.fhir.org/ig/HL7/fhir-testing-ig/en/StructureDefinition-shareabletestscript.html) (profile on TestScript) | [fhir-testing-ig](https://build.fhir.org/ig/HL7/fhir-testing-ig/) | OK |

---

## All incubated operations

| Operation | Incubator IG | Status |
|-----------|-------------|--------|
| [CapabilityStatement $conforms](https://build.fhir.org/ig/HL7/capstmt/OperationDefinition-CapabilityStatement-conforms.html) | [capstmt](https://build.fhir.org/ig/HL7/capstmt/) | OK |
| [CapabilityStatement $implements](https://build.fhir.org/ig/HL7/capstmt/OperationDefinition-CapabilityStatement-implements.html) | [capstmt](https://build.fhir.org/ig/HL7/capstmt/) | OK |
| [CapabilityStatement $subset](https://build.fhir.org/ig/HL7/capstmt/OperationDefinition-CapabilityStatement-subset.html) | [capstmt](https://build.fhir.org/ig/HL7/capstmt/) | OK |
| [ChargeItemDefinition $apply](https://build.fhir.org/ig/HL7/admin-incubator/en/OperationDefinition-ChargeItemDefinition-apply.html) | [admin-incubator](https://build.fhir.org/ig/HL7/admin-incubator/) | OK |
| [CodeSystem $find-matches](https://build.fhir.org/ig/HL7/txmodule-incubator/en/OperationDefinition-CodeSystem-find-matches.html) | [txmodule-incubator](https://build.fhir.org/ig/HL7/txmodule-incubator/) | OK |
| [ConceptMap $closure](https://build.fhir.org/ig/HL7/txmodule-incubator/en/OperationDefinition-ConceptMap-closure.html) | [txmodule-incubator](https://build.fhir.org/ig/HL7/txmodule-incubator/) | OK |
| [Encounter $everything](https://build.fhir.org/ig/HL7/admin-incubator/en/OperationDefinition-Encounter-everything.html) | [admin-incubator](https://build.fhir.org/ig/HL7/admin-incubator/) | OK |
| [EpisodeOfCare $everything](https://build.fhir.org/ig/HL7/admin-incubator/en/OperationDefinition-EpisodeOfCare-everything.html) | [admin-incubator](https://build.fhir.org/ig/HL7/admin-incubator/) | OK |
| [$feature-query](https://build.fhir.org/ig/HL7/capstmt/OperationDefinition-feature-query.html) | [capstmt](https://build.fhir.org/ig/HL7/capstmt/) | OK |
| [List $find](https://build.fhir.org/ig/HL7/api-incubator-ig/OperationDefinition-List-find.html) | [api-incubator-ig](https://build.fhir.org/ig/HL7/api-incubator-ig/) | OK |
| [Patient $everything](https://build.fhir.org/ig/HL7/admin-incubator/en/OperationDefinition-Patient-everything.html) | [admin-incubator](https://build.fhir.org/ig/HL7/admin-incubator/) | OK |
| [Patient $merge](https://build.fhir.org/ig/HL7/admin-incubator/en/OperationDefinition-Patient-merge.html) | [admin-incubator](https://build.fhir.org/ig/HL7/admin-incubator/) | OK |
| [Resource $graph](https://build.fhir.org/ig/HL7/api-incubator-ig/OperationDefinition-Resource-graph.html) | [api-incubator-ig](https://build.fhir.org/ig/HL7/api-incubator-ig/) | OK |
| [Resource $large-resource-add](https://build.fhir.org/ig/HL7/api-incubator-ig/OperationDefinition-Resource-large-resource-add.html) | [api-incubator-ig](https://build.fhir.org/ig/HL7/api-incubator-ig/) | OK |
| [Resource $large-resource-filter](https://build.fhir.org/ig/HL7/api-incubator-ig/OperationDefinition-Resource-large-resource-filter.html) | [api-incubator-ig](https://build.fhir.org/ig/HL7/api-incubator-ig/) | OK |
| [Resource $large-resource-remove](https://build.fhir.org/ig/HL7/api-incubator-ig/OperationDefinition-Resource-large-resource-remove.html) | [api-incubator-ig](https://build.fhir.org/ig/HL7/api-incubator-ig/) | OK |
| [Resource $meta](https://build.fhir.org/ig/HL7/api-incubator-ig/OperationDefinition-Resource-meta.html) | [api-incubator-ig](https://build.fhir.org/ig/HL7/api-incubator-ig/) | OK |
| [Resource $meta-add](https://build.fhir.org/ig/HL7/api-incubator-ig/OperationDefinition-Resource-meta-add.html) | [api-incubator-ig](https://build.fhir.org/ig/HL7/api-incubator-ig/) | OK |
| [Resource $meta-delete](https://build.fhir.org/ig/HL7/api-incubator-ig/OperationDefinition-Resource-meta-delete.html) | [api-incubator-ig](https://build.fhir.org/ig/HL7/api-incubator-ig/) | OK |
| DocumentReference $generate | [api-incubator-ig](https://build.fhir.org/ig/HL7/api-incubator-ig/) | Missing (planned, not in build) |
| SpecimenDefinition $apply | [api-incubator-ig](https://build.fhir.org/ig/HL7/api-incubator-ig/) | Missing (planned, not in build) |

---

## All other incubated pages

| Page | Incubator IG | Status |
|------|-------------|--------|
| [Asynchronous Interaction Request Pattern](https://build.fhir.org/ig/HL7/api-incubator-ig/async-interaction.html) | [api-incubator-ig](https://build.fhir.org/ig/HL7/api-incubator-ig/) | OK |
| [Asynchronous Bulk Data Request Pattern](https://build.fhir.org/ig/HL7/api-incubator-ig/async-bulk.html) | [api-incubator-ig](https://build.fhir.org/ig/HL7/api-incubator-ig/) | OK |
| [Operations for Large Resources (e.g., Groups/Lists)](https://build.fhir.org/ig/HL7/api-incubator-ig/operations-for-large-resources.html) | [api-incubator-ig](https://build.fhir.org/ig/HL7/api-incubator-ig/) | OK |
| [FHIRPath Extensions for FHIR](https://build.fhir.org/ig/HL7/api-incubator-ig/fhirpath.html) | [api-incubator-ig](https://build.fhir.org/ig/HL7/api-incubator-ig/) | OK |
| [Non Patient](https://build.fhir.org/ig/HL7/data-access-policies/en/non-patient.html) | [data-access-policies](https://build.fhir.org/ig/HL7/data-access-policies/) | OK |
| [Consent](https://build.fhir.org/ig/HL7/data-access-policies/en/consent.html) | [data-access-policies](https://build.fhir.org/ig/HL7/data-access-policies/) | OK |
| [Residual](https://build.fhir.org/ig/HL7/data-access-policies/en/residual.html) | [data-access-policies](https://build.fhir.org/ig/HL7/data-access-policies/) | OK |
| [Overriding](https://build.fhir.org/ig/HL7/data-access-policies/en/overriding.html) | [data-access-policies](https://build.fhir.org/ig/HL7/data-access-policies/) | OK |
| [Provider Directory Fine Grain](https://build.fhir.org/ig/HL7/data-access-policies/en/providerDirectoryFineGrain.html) | [data-access-policies](https://build.fhir.org/ig/HL7/data-access-policies/) | OK |
| [Fine Grain Patient Access](https://build.fhir.org/ig/HL7/data-access-policies/en/fineGrainPatientAccess.html) | [data-access-policies](https://build.fhir.org/ig/HL7/data-access-policies/) | OK |
| [Patient Directory](https://build.fhir.org/ig/HL7/data-access-policies/en/patientDirectory.html) | [data-access-policies](https://build.fhir.org/ig/HL7/data-access-policies/) | OK |

## Notes for the FHIR Management Group (R6 transition)

<details>
<summary>Show details</summary>

**Still in R6 core, awaiting final incubator destination:**

- None detected at this compile. All previously-tracked immature resources (ChargeItem, ChargeItemDefinition, EncounterHistory, PersonalRelationship, VerificationResult, InsurancePlan, InsuranceProduct, Invoice, Contract, Citation/PublicationRecord, DeviceDispense, DeviceUsage, SupplyDelivery, SupplyRequest, Transport, InventoryItem, InventoryReport, BiologicallyDerivedProductDispense, GenomicStudy, MolecularDefinition, ImmunizationEvaluation, ImmunizationRecommendation, ClinicalAssessment, ConditionDefinition, Linkage, FormularyItem, TestPlan, TestReport, TestScript, Permission, GraphDefinition) are no longer in the R6 core resourcelist.

**Removed from R6 core but no incubator home yet:**

- **Contract** — listed as "in fm-incubator repo but not in build" on the previous Confluence page. Still not present in the current fm-incubator build (2026-11-25). Needs to be published or formally parked.
- **Contributorship** — removed from ebm-incubator repo on 2026-05-19 (per prior page). No incubator destination has been assigned, and the resource is absent from all current builds.

**Changes since last compile (2026-07-17):**

- **New IG: fhir-incubators** (`hl7.fhir.uv.incubators`) — an HL7-published meta IG that lists all incubator IGs. Builds OK, no artifacts.
- **New IG: sample-incubator-ig** (`hl7.fhir.uv.sample-incubator`) — a template/sample incubator IG. Builds, no artifacts.
- **admin-incubator**: InsurancePlan and InsuranceProduct have been **removed** from admin-incubator (previously listed as "expected to move to fm-incubator"). Admin-incubator now has 5 resources (down from 7).
- **fm-incubator**: InsurancePlan and InsuranceProduct have **moved in** from admin-incubator. fm-incubator now hosts 5 resources (EnrollmentRequest, EnrollmentResponse, InsurancePlan, InsuranceProduct, Invoice), up from 3.
- **ebm-incubator**: Citation has been **renamed to PublicationRecord**. The StructureDefinition id/type is now `PublicationRecord`. Contributorship remains deleted.
- **data-access-policies**: Four extensions (permission-rule-expression, permission-from-consent, permission-K-anonymity, permission-imposed-on-bundle) have been **added** since the last compile (was 1 resource only).
- **api-incubator-ig**: Added a new content page `async-bundle.html` ("Asynchronous Interaction Request Pattern (moved)"). DocumentReference $generate and SpecimenDefinition $apply remain marked as planned but absent.

**Missing content (planned but not yet in build):**

- api-incubator-ig: `DocumentReference $generate` (Confluence-listed, not in current build)
- api-incubator-ig: `SpecimenDefinition $apply` (Confluence-listed, not in current build)
- fm-incubator: Contract (in repo per prior note, absent from build)

**Build error counts (all builds succeed; errors are IG-internal validation issues, not fatal):**

- admin-incubator: 21 errors, 22 warnings
- immunization-incubator: 45 errors, 3 warnings
- api-incubator-ig: 16 errors, 25 warnings
- fhir-testing-ig: 127 errors, 69 warnings
- data-access-policies: 2 errors, 0 warnings
- txmodule-incubator: 1 errors, 0 warnings
- pc-incubator: 33 errors, 42 warnings
- phx-incubator: 3 errors, 3 warnings
- fm-incubator: 4 errors, 8 warnings
- fhir-incubators: 1 errors, 0 warnings
- sample-incubator-ig: 5 errors, 1 warnings

</details>

---

Compiled 2026-11-27 from [build.fhir.org](https://build.fhir.org) CI builds and [HL7 GitHub](https://github.com/HL7).