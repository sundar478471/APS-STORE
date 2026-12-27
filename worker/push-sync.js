async function pushSync() {
  const url = "https://abirami-paper-stores-api.alagappan3580.workers.dev/api/v1/backup";

  const payload = {
    categories: [
      { id: 1, name: "Notebooks", description: "All kinds of notebooks", isActive: true },
      { id: 2, name: "Printing Paper", description: "A4, A3, legal papers", isActive: true }
    ],
    brands: [
      { id: 1, name: "JK Paper", isActive: true },
      { id: 2, name: "Classmate", isActive: true }
    ],
    units: [
      { id: 1, name: "Piece", symbol: "Pc", isActive: true },
      { id: 2, name: "Ream", symbol: "Ream", isActive: true }
    ],
    items: [
      {
        id: 1,
        code: "JK-A4-75",
        name: "JK Copier A4 75GSM",
        categoryId: 2,
        brandId: 1,
        unitId: 2,
        gsm: 75,
        size: "A4",
        shopStock: 50,
        godownStock: 200,
        minimumStock: 10,
        isActive: true,
        createdAt: Date.now(),
        updatedAt: Date.now()
      }
    ],
    transactions: [],
    users: [
      {
        id: 1,
        uid: "admin_uid_123",
        username: "admin",
        email: "sundar478471@gmail.com",
        fullName: "Sundaram Alagappan",
        mobileNumber: "9876543210",
        role: "ADMIN",
        isActive: true
      }
    ]
  };

  console.log("Pushing Firestore data representation to Cloudflare D1 via Worker...");
  try {
    const response = await fetch(url, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "X-Request-ID": "sync-script-" + Date.now()
      },
      body: JSON.stringify(payload)
    });

    const data = await response.json();
    console.log("Response status:", response.status);
    console.log("Response body:", JSON.stringify(data, null, 2));
  } catch (err) {
    console.error("Sync failed:", err);
  }
}

pushSync();
