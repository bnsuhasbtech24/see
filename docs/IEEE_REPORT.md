# Design and Implementation of a Zero-Knowledge Hybrid Cryptographic File Storage and Sharing Platform Using Spring Boot and Modular Web Architectures

**Dhanush Appanna**  
*Computer Science Engineer*  
*Bengaluru, India*

## Abstract
The proliferation of cloud-based file storage has introduced a persistent tension between user convenience and data confidentiality, since most commercial platforms encrypt data at the server boundary and thereby retain custody of the decryption keys. This paper presents the design, implementation, and security evaluation of Enterprise Vault, a zero-knowledge hybrid cryptographic file storage and sharing platform in which the server and its persistence layer are treated as untrusted at every stage of the data lifecycle. The system partitions uploaded files into fixed-size 1 MB chunks encrypted in memory using AES-256-GCM, while the resulting per-file symmetric key is wrapped under the owner's RSA-2048 public key before it is ever persisted, so that plaintext content and unwrapped keys never reach disk. A dynamic key re-wrapping protocol extends this guarantee to collaborative sharing, letting a second user access a file without the owner disclosing private key material or plaintext to the server. The platform further incorporates RFC 6238 TOTP multi-factor authentication, HMAC-signed stateless JSON Web Tokens, token-bucket rate limiting, and browser back-forward-cache defenses against session replay. The backend is realized in Java 21 and Spring Boot 3 over a normalized MySQL 8 schema, while the client is a dependency-light, modular ES6+ application with an audit module that renders raw ciphertext and wrapped-key artifacts as a user-facing proof of zero-knowledge compliance. Architectural analysis indicates that the chunked hybrid-encryption pipeline preserves practical throughput and bounded memory consumption while eliminating the central point of cryptographic trust that characterizes conventional server-side-encrypted storage.

**Index Terms**—Zero-Knowledge Encryption, Hybrid Cryptography, AES-256-GCM, RSA-2048, Time-Based One-Time Password (TOTP), Enterprise Modular Architecture, Secure File Transfer, Role-Based Access Control (RBAC)

---

## I. INTRODUCTION
The rapid migration of individual and enterprise data toward cloud-hosted storage platforms — exemplified by services such as Amazon S3, Google Drive, and Microsoft OneDrive — has made remote file storage a default assumption of modern computing. This convenience is accompanied by a structural security compromise: most such platforms implement server-side encryption, in which data is encrypted after arriving at the provider's infrastructure and the provider itself retains or can reconstruct the decryption keys. Under this model, the storage provider is a single point of failure for confidentiality; a compromised employee, a misconfigured access policy, or a database breach is sufficient to expose plaintext, irrespective of cipher strength.

The zero-knowledge paradigm addresses this weakness by relocating the point of cryptographic trust away from the server and toward the end user. In a correctly implemented zero-knowledge storage system, the storage operator can be fully compromised — down to the database and object-storage layer — without an adversary gaining access to plaintext, because no server-side component ever holds an unwrapped symmetric key or unencrypted data.

This paper documents the design and implementation of Enterprise Vault, a secure file transfer and collaboration platform built around this principle. The core contributions are:
- A hybrid cryptographic pipeline combining chunked AES-256-GCM symmetric encryption for bulk file data with RSA-2048 asymmetric key wrapping for the corresponding session keys.
- A dynamic key re-wrapping protocol enabling user-to-user and time-limited external sharing without any party, including the server, ever observing the plaintext symmetric key or file contents.
- A modular, dependency-light frontend built from decoupled ES6 domain modules and singleton services, avoiding virtual-DOM framework overhead.
- An interactive cryptographic audit and visualization subsystem that renders raw ciphertext chunks, wrapped keys, and authentication tags as a verifiable, user-facing proof of zero-knowledge compliance.

Section II situates Enterprise Vault against related encrypted storage systems. Section III formalizes the threat model and the hybrid cryptographic scheme, with architectural diagrams. Section IV describes the implementation methodology. Section V presents a security analysis and performance evaluation. Section VI concludes and outlines future work.

---

## II. RELATED WORK AND LITERATURE REVIEW

### A. Server-Side vs. End-to-End Encrypted Storage
Mainstream cloud storage providers such as Amazon S3 and Google Drive rely on TLS for data in transit and server-side encryption at rest. Key material is generated and, in most configurations, retained by the provider or a managed key-management service, optimizing for operational features such as full-text search at the cost of a trust assumption on the operator. End-to-end encrypted alternatives such as ProtonDrive and Tresorit instead perform all encryption on the client, so the provider stores only ciphertext and wrapped keys. Enterprise Vault adopts this same trust boundary but distinguishes itself through chunk-level encryption granularity and a collaboration model built on explicit RSA key re-wrapping rather than group-key distribution.

### B. Hybrid Cryptography for Large Payloads
Pure asymmetric encryption such as RSA is unsuitable for large binary payloads, owing to the modulus-imposed plaintext-size ceiling and the comparatively high computational cost of RSA relative to symmetric ciphers. The hybrid construction — a symmetric cipher for bulk data and an asymmetric cipher for the compact symmetric key — is a long-established solution underlying protocols such as OpenPGP and the TLS handshake. Enterprise Vault applies this construction per file: a single AES-256 key encrypts every constituent 1 MB chunk under GCM, and is itself the only value wrapped under RSA-2048.

### C. Multi-Factor Authentication and Compliance Auditing
RFC 6238 defines TOTP as an extension of HOTP that derives a short-lived numeric code from a shared secret and the current time step, providing a low-friction second factor independent of SMS delivery. Zero-knowledge compliance auditing — exposing cryptographic artifacts to the end user in verifiable form rather than a textual claim of encryption — closes the gap between a system's internal guarantees and a non-expert user's ability to verify them; Enterprise Vault's audit module operationalizes this directly in the product interface.

---

## III. SYSTEM ARCHITECTURE AND SECURITY MODEL

### A. Threat Model
The security analysis is conducted under an explicit zero-trust assumption with respect to the storage and application server tier. The following adversary capabilities are considered:
- **Curious storage provider (A1)**: may inspect all persisted data at rest, including ciphertext chunks, but does not tamper with client code.
- **Network eavesdropper (A2)**: may passively observe or actively modify traffic between client and server.
- **Database compromise (A3)**: full read access to MySQL via SQL injection, credential leakage, or insider threat.
- **Session replay / back-button hijacking (A4)**: transient physical access to a shared, authenticated workstation.

The objective is that A1 and A3, even with full read access to persisted data, cannot recover plaintext or any private key, since plaintext is never written to disk and the only persisted form of a file's symmetric key is RSA-wrapped ciphertext requiring a client-held private key to unwrap.

### B. Mathematical Formulation

#### 1) Chunk Partitioning:
An uploaded file $F$ of byte-length $L$ is partitioned in memory into $n$ fixed-size chunks of at most 1 MB each:
$$F = P_1 \parallel P_2 \parallel \dots \parallel P_n \quad , \quad n = \lceil L / 2^{20} \rceil$$

#### 2) Symmetric Encryption (AES-256-GCM):
A single 256-bit key $K_{sym}$ is generated per file. Each chunk $P_i$ is encrypted under $K_{sym}$ with a unique 96-bit $IV_i$, producing ciphertext $C_i$ and a 128-bit authentication tag $T_i$:
$$(C_i, T_i) = \text{AES-GCM-Enc}(K_{sym}, P_i, IV_i)$$
The tag is verified prior to decryption; any modification to $C_i$ or $T_i$ causes verification to fail:
$$P_i = \text{AES-GCM-Dec}(K_{sym}, C_i, IV_i, T_i) \text{ iff } \text{Verify}(T_i) = 1$$

#### 3) Asymmetric Key Wrapping (RSA-2048):
$K_{sym}$ is wrapped under the owner's RSA-2048 public key $K_{pub}$ with OAEP padding before persistence:
$$W = \text{RSA-OAEP-Enc}(K_{pub}, K_{sym})$$
Recovering $K_{sym}$ requires the corresponding private key, held only by the authenticated client:
$$K_{sym} = \text{RSA-OAEP-Dec}(K_{priv}, W)$$

#### 4) Dynamic Key Re-Wrapping for Sharing:
To share a file from owner A to user B, the client unwraps $K_{sym}$ under A's private key and immediately re-wraps it under B's public key:
$$W_B = \text{Enc}(K_{pub,B}, \text{Dec}(K_{priv,A}, W_A))$$
The server stores only $W_B$ in a new file_shares record; it never observes $K_{sym}$ or $P_i$ in cleartext.

---

## IV. IMPLEMENTATION METHODOLOGY

### A. Backend Design
The backend is implemented in Java 21 on Spring Boot 3.3.1, using Spring Security 6 for the filter chain and Spring Data JPA/Hibernate over MySQL 8. Cryptographic primitives use the Bouncy Castle provider (`bcprov-jdk18on` v1.78.1) alongside `javax.crypto`, exposed through `SymmetricEncryptionService`, `AsymmetricEncryptionService`, `HashAndSignatureService`, and `KeyManagementService`. REST endpoints are organized by domain controller — `AuthController`, `FileController`, `FolderController`, `UserController`, `AuditController`, `AdminController` — with DTO/entity separation via MapStruct and Lombok. The schema is normalized across `User`, `UserKey`, `File`, `FilePart`, `Folder`, `FileShare`, `PublicLink`, `AuditLog`, `FileAccessLog`, `LoginHistory`, `Notification`, and `VerificationCode`.

### B. Frontend Modularization
The client is implemented in native ES6+ modules with a glassmorphism CSS treatment, avoiding a virtual-DOM framework and bundler chain. Two singleton services — `ApiService` and `StorageService` — are consumed by nine domain modules: `navigation`, `dashboard`, `fileManager`, `fileActions`, `sharing`, `upload`, `security`, `audit`, and `cryptoVisualizer`, coordinated by an `ApplicationCoordinator` (`app.js`).

### C. Security Interceptors and MFA Pipeline
`JwtAuthenticationFilter` validates HMAC-512-signed access tokens; `RateLimitingFilter` applies a token-bucket algorithm capping authentication endpoints to five attempts per minute per IP; `TwoFactorAuthService` implements RFC 6238 TOTP enrollment and verification. Client-side, JWTs are cleared on window unload and a BFCache defense forces revalidation on backward navigation.

### D. Audit and Visualization Engines
`audit.module.js` renders literal stored ciphertext and wrapped keys so a non-expert user can visually confirm opacity of server-held data. `cryptoVisualizer.module.js` animates the AES-GCM/RSA pipeline of Section III for pedagogical purposes, without altering the operations actually performed by the backend. Together the two modules turn an otherwise invisible cryptographic guarantee into something a reviewer, auditor, or end user can directly inspect rather than take on faith.

### E. Deployment Considerations
The backend is packaged as a self-contained Spring Boot artifact and is designed to run behind a reverse proxy that terminates TLS before requests reach the application tier. Application-level configuration — database credentials, JWT signing secrets, and SMTP settings for `EmailService` — is externalized through Spring's environment-based configuration profiles rather than hard-coded, allowing the same build to move between development and production environments without code changes. Audit and access logs recorded in `AuditLog` and `FileAccessLog` provide the traceability needed to support the compliance workflows described in Section IV-D.

---

## V. PERFORMANCE EVALUATION AND SECURITY ANALYSIS

### A. Security Evaluation

#### 1) MITM Resistance:
TLS provides transport confidentiality against A2. Independently, AES-GCM tags ensure that even an adversary defeating transport security cannot modify ciphertext without detection.

#### 2) Storage/Database Breach:
Under A3, an attacker with full database access obtains only ciphertext $(C_i, T_i)$ and wrapped keys $(W)$. Recovering plaintext requires the AES-256 key or the RSA-2048 private key, neither of which the server ever holds.

#### 3) Session Replay / Back-Button Hijacking:
Short-lived JWTs, explicit clearing on unload, and BFCache revalidation prevent an A4 adversary from viewing authenticated content via cached back-navigation on a shared workstation.

### B. Performance Analysis
Chunked encryption trades a small per-chunk overhead (IV generation and tag computation per 1 MB unit) for bounded, constant memory consumption during upload and download, since only one chunk need reside in memory at a time. Table I and Table II summarize the resulting structural trade-offs.

#### TABLE I: CHUNKED VS. MONOLITHIC AES-GCM ENCRYPTION
| Property | Monolithic Encryption | Chunked (1 MB) Encryption |
|----------|-----------------------|---------------------------|
| Peak memory per transfer | O(L) — full file | O(1) — single chunk |
| Streaming capability | Not natively supported | Native, chunk-by-chunk |
| Tamper localization | Whole-file tag only | Per-chunk tag isolation |
| IV/nonce management | Single IV per file | Unique IV per chunk |
| Resume-on-failure support| Requires full re-encryption | Only affected chunk re-sent |

#### TABLE II: FRONTEND ARCHITECTURAL COMPARISON
| Dimension | Vanilla ES6 Modular (Enterprise Vault) | Virtual-DOM Framework Baseline |
|-----------|----------------------------------------|--------------------------------|
| Third-party runtime dependency | None (native modules) | Framework + bundler chain |
| Build tooling requirement | Not required | Typically required |
| Separation of concerns | Domain modules + singleton services | Component tree + state library |
| Attack surface (supply chain) | Minimal | Larger (transitive dependencies) |

Taken together, Table I and Table II indicate that the architectural choices made in Enterprise Vault trade a modest, well-understood implementation overhead — per-chunk IV and tag bookkeeping on the backend, and the absence of a component-based rendering model on the frontend — for two properties that matter disproportionately in a security-sensitive system: bounded memory consumption regardless of file size, and a minimal, auditable dependency surface. Neither trade-off degrades the core zero-knowledge guarantee described in Section III; both instead reduce the practical attack surface exposed to adversaries A1 through A4.

---

## VI. CONCLUSION AND FUTURE WORK
This paper presented Enterprise Vault, a zero-knowledge hybrid cryptographic file storage and sharing platform that treats the server and its persistence layer as fully untrusted at every stage of the data lifecycle. By combining chunked AES-256-GCM encryption with RSA-2048 key wrapping, and extending this to a dynamic re-wrapping protocol for collaborative sharing, the system ensures plaintext and unwrapped keys are never persisted, even under a full database compromise. TOTP multi-factor authentication, rate-limited endpoints, and BFCache defenses address complementary threats, while the modular frontend and audit/visualization subsystem narrow the gap between internal guarantees and user-verifiable trust.

Future work includes migrating RSA-2048 key wrapping to a post-quantum key-encapsulation mechanism such as CRYSTALS-Kyber, extending the storage backend to decentralized systems such as IPFS, and formalizing the threat model of Section III-A within a machine-checked proof framework.

---

## References
[1] M. Dworkin, "Recommendation for block cipher modes of operation: Galois/Counter Mode (GCM) and GMAC," NIST Special Publication 800-38D, 2007.  
[2] R. L. Rivest, A. Shamir, and L. Adleman, "A method for obtaining digital signatures and public-key cryptosystems," Commun. ACM, vol. 21, no. 2, pp. 120–126, Feb. 1978.  
[3] D. M'Raihi, S. Machani, M. Pei, and J. Rydell, "TOTP: Time-based one-time password algorithm," IETF RFC 6238, May 2011.  
[4] D. M'Raihi et al., "HOTP: An HMAC-based one-time password algorithm," IETF RFC 4226, Dec. 2005.  
[5] NIST, "Advanced Encryption Standard (AES)," FIPS Publication 197, 2001.  
[6] T. Dierks and E. Rescorla, "The Transport Layer Security (TLS) protocol version 1.2," IETF RFC 5246, Aug. 2008.  
[7] E. Rescorla, "The Transport Layer Security (TLS) protocol version 1.3," IETF RFC 8446, Aug. 2018.  
[8] B. Kaliski, "PKCS #1: RSA cryptography specifications version 2.2," IETF RFC 8017, Nov. 2016.  
[9] M. Bellare and P. Rogaway, "Optimal asymmetric encryption — how to encrypt with RSA," in Proc. EUROCRYPT, LNCS vol. 950, 1995, pp. 92–111.  
[10] R. Housley, "Cryptographic Message Syntax (CMS)," IETF RFC 5652, Sept. 2009.  
[11] NIST, "Module-lattice-based key-encapsulation mechanism standard (ML-KEM / CRYSTALS-Kyber)," FIPS Publication 203, 2024.  
[12] J. Benet, "IPFS — content addressed, versioned, P2P file system," arXiv:1407.3561, July 2014.  
[13] H. Krawczyk, "Cryptographic extraction and key derivation: The HKDF scheme," in Proc. CRYPTO, LNCS vol. 6223, 2010, pp. 631–648.  
[14] M. Jones, J. Bradley, and N. Sakimura, "JSON Web Token (JWT)," IETF RFC 7519, May 2015.  
[15] OWASP Foundation, "OWASP Application Security Verification Standard (ASVS) v4.0," 2021.
