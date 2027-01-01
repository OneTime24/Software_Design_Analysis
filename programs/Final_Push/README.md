# SDA Final Exam Prep — Java Programs (CS3004)

Standalone, zero-dependency Java implementations for all **Design Patterns** and **Past Paper / Quiz programming questions** covered in Software Design & Analysis (FAST-NUCES Peshawar).

## Structure

### `design_patterns/`
- **Creational**
  - `SingletonChocolateBoiler.java` — Lazy Singleton
  - `FactoryMethodVehicle.java` — Factory Method
  - `BuilderHouse.java` — Fluent Builder
- **Structural**
  - `AdapterXmlToJson.java` — Adapter
  - `BridgeShapeColor.java` — Bridge
  - `ProxyYouTubeCache.java` — Caching Proxy
  - `DecoratorCoffee.java` — Decorator (Russian doll wrapping)
- **Behavioral**
  - `StrategyDuck.java` — Strategy
  - `StateDocument.java` — State
  - `ChainLeaveApproval.java` — Chain of Responsibility

### `past_papers_and_quizzes/`
- `Quiz4_Q2_MarketplaceSeller.java` — Abstract Class & Polymorphism
- `Quiz5_Q1_RestaurantISP.java` — ISP Fix
- `Quiz5_Q2_ReminderServiceSOLID.java` — SRP + OCP + DIP Fix
- `Spring2025_Q5_WelcomeBookPoint.java` — Online Bookstore (`PrintBookInfo`, `PrintInvoice`)
- `Spring2025_Q6a_LibrarySRP.java` — SRP Fix
- `Spring2025_Q6b_AccountLSP.java` — LSP Fix
- `Fall2025_Q5_BankLoanChain.java` — Chain of Responsibility (Loan Approval)
- `Fall2025_Q7_OrderServicePayment.java` — DIP + OCP Fix
- `Spring2026_Q3_VehicleRange.java` — Polymorphism / OCP
- `Spring2026_Q4_SuspicionLogSingleton.java` — Lazy Singleton (`SuspicionLog`)

## How to Run Any File
```bash
javac path/to/FileName.java
java -cp path/to FileName
```
