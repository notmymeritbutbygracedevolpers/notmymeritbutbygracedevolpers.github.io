package app.printnest.core.policy

/** Pages set like the policies of Indian insurers. All people, numbers and places on them are made up. */
internal class Sheet(private val width: Float = 595f, private val height: Float = 842f) {
    private val glyphs = ArrayList<Glyph>()

    /** Writes [text] with its left end at [x] and its foot at [y]. */
    fun at(x: Double, y: Double, text: String, size: Float = 8f) = apply {
        text.forEachIndexed { i, c -> glyphs += Glyph(c.toString(), x.toFloat() + i * size * 0.5f, y.toFloat(), size * 0.5f, size) }
    }

    fun page() = PageText.of(width, height, glyphs)
}

internal object Layouts {
    /** National Insurance, motor schedule in Hindi and English. */
    fun nationalMotor() = listOf(
        Sheet().at(54.3, 30.8, "\u092A\u0949\u0932\u093F\u0938\u0940 Policy Schedule - Motor - Private Car - Package").at(54.3, 42.8, "Policy Number:").at(54.3, 53.7, "111222333444555666")
            .at(222.5, 76.2, "\u0928\u093E\u092E Name: Mr Agent Person").at(222.5, 86.3, "Contact Number: 9400000001").at(54.3, 96.4, "Office Address: PALA").at(54.3, 105.6, "BUSINESS OFFICE First Floor").at(54.3, 121.7, "Kerala, - 686575.")
            .at(222.5, 146.6, "email:customer.support@nic.co.in")
            .at(54.2, 204.2, "\u0917\u094D\u0930\u093E\u0939\u0915 Customer Name: ASHA THOMAS").at(306.6, 204.2, "Customer ID: 9500000000").at(480.0, 204.2, "\u092A\u0948\u0928 PAN:")
            .at(54.2, 214.8, "\u092A\u0924\u093E Address: VELLARAPALLIL HOUSE,PARATHODE P.O").at(306.6, 214.8, "\u092B\u094B\u0928 Phone: ********10")
            .at(54.2, 224.0, "KANJIRAPPALLY KOTTAYAM KERALA. KERALA,PARATHODU,").at(54.2, 232.9, "\u0936\u0939\u0930/City: KOTTAYAM - DISTRICT OTHERS, /District: KOTTAYAM, /State:").at(306.6, 239.2, "E-Mail: ******il@example.com")
            .at(54.2, 243.0, "KERALA,/ PIN: 686512.").at(56.1, 253.1, "/Cell: ********10")
            .at(58.2, 267.7, "Policy Effective from effect time 00:00 hours, on 23/12/2026 to midnight of 22/12/2027")
            .at(253.4, 306.4, "Proposal Number and Date 99000000000000000001 Dt. 17/12/2026").at(84.2, 386.3, "Total Amount").at(209.0, 386.3, "` 14,267.00").at(400.9, 386.3, "Dt.22/12/2025 99000000000000000002").at(311.5, 389.2, "Number and Expiry Date").at(400.9, 395.9, "Dt.22/12/2026")
            .at(54.3, 405.4, "(/Rupees Fourteen Thousand Two Hundred Sixty Seven Only.)").at(54.3, 439.3, "Vehicle IDV").at(175.0, 439.3, "` 5,50,000.00").at(278.0, 439.3, "Regn. Number").at(400.0, 439.3, "KL-99-J-1234").page(),
        Sheet().at(54.4, 299.4, "Name & Address of Insured").at(54.4, 314.8, "Validated Mobile number of the vehicle owner").at(320.0, 314.8, "9999900010").page(),
    )

    /** National Insurance, two-wheeler from the agents' portal: a receipt and then the certificate. */
    fun nationalPortal() = listOf(
        Sheet().at(14.2, 135.6, "Name :").at(56.8, 135.6, "Mr BABU K R").at(290.0, 135.6, "Agent Code :").at(380.0, 135.6, "9000000000").at(14.2, 144.6, "Address : PUTHENPURACKAL HOUSE,").at(290.0, 144.6, "Collection Number : 57000000000000000001")
            .at(56.8, 153.6, "PARATHODE P.O, KANJIRAPPALLY").at(290.0, 153.6, "Collection Date :").at(56.8, 162.6, ",KOTTAYAM , KERALA ,").at(14.2, 171.6, "Pin Code : 686512").at(14.2, 203.1, "a sum of").at(80.0, 203.1, "1928 (RUPEES ONE THOUSAND NINE HUNDRED TWENTY EIGHT ONLY) by CD").page(),
        Sheet().at(227.2, 120.7, "National Insurance Company Ltd.").at(20.8, 159.3, "Policy No: 57000000000000000002").at(200.0, 159.3, "2W 1 Year Liability Only").at(330.0, 159.3, "from 00:00 Hrs of 30/12/2026 to Midnight of 29/12/2027")
            .at(19.9, 186.6, "Name : Mr BABU K R").at(19.9, 200.2, "Address : PUTHENPURACKAL HOUSE, PARATHODE P.O, KANJIRAPPALLY ,KOTTAYAM , KERALA ,").at(19.9, 213.8, "Pincode : 686512").at(200.0, 213.8, "Telephone : xxxxxxxx36").at(380.0, 213.8, "Email : xxxxxxxxxxil@example.com")
            .at(22.6, 241.0, "Channel : AGENT PERSON").at(200.0, 241.0, "Mobile : 9400000001").at(32.6, 295.5, "Reg. No.").at(100.0, 295.5, "Engine No.").at(23.4, 309.1, "KL-99-F-8119").at(100.0, 309.1, "JF00000000000")
            .at(20.1, 415.3, "Legal Liability Cover").at(400.0, 415.3, "714.00").at(20.1, 426.7, "Total Premium").at(400.0, 426.7, "714.00").at(20.2, 620.7, "Gross Premium Payable (Rs.)").at(400.0, 620.7, "1,928.00")
            .at(20.3, 769.4, "Prev Policy :").at(105.0, 769.4, "National Insurance Company Limited (Pol No: 99000000000000000003 Expiry Date: 29/12/2026)").page(),
        Sheet().at(34.1, 485.2, "Customer Name").at(150.0, 485.2, "Mr BABU K R").at(300.0, 485.2, "Customer Signature").page(),
    )

    /** National Insurance, a health policy for a family. */
    fun nationalHealth() = listOf(
        Sheet().at(48.7, 36.1, "/ Policy Schedule- /New National Parivar Mediclaim").at(48.7, 108.7, "/Office Address: PALA /Name: Mr Agent Person").at(216.5, 119.9, "Contact Number: 9400000001").at(216.5, 197.0, "/email:customer.support@nic.co.in")
            .at(49.2, 237.7, "/Customer Name: MR ANIL K V").at(301.7, 233.1, "/Customer ID:").at(420.0, 237.7, "/PAN:").at(49.2, 256.3, "/ Address: KUNNEL HOUSE,").at(301.7, 256.3, "/AADHAR:").at(49.2, 263.2, "PARATHODE P O,").at(49.2, 272.5, "KANJIRAPPALLY,").at(301.7, 272.5, "/Phone: ********84")
            .at(49.2, 282.9, "MUNDAKAYAM., /City: KOTTAYAM - DISTRICT OTHERS, /").at(49.2, 294.7, "District: KOTTAYAM, /State: KERALA, /PIN: 686513.").at(51.4, 306.4, "/Cell: ********84")
            .at(53.3, 321.9, "Policy: 23/12/2025 19:00 22/12/2026 /Policy Effective from 19:00 hours, on 23/12/2025 to").at(49.3, 334.6, "midnight of 22/12/2026").at(59.4, 490.4, "/Total Amount").at(210.0, 490.4, "` 12,636.00").at(49.3, 518.3, "(/Rupees Twelve Thousand Six Hundred Thirty Six /Only.)").page(),
    )

    /** United India, private car. The address stands in a narrow column on page 1 and in one line on page 2. */
    fun united() = listOf(
        Sheet().at(214.5, 104.8, "UNITED INDIA INSURANCE COMPANY LIMITED").at(21.4, 163.5, "Name of the Insured").at(105.5, 163.5, "MR SHAJI PAUL").at(297.1, 163.5, "SOME BUILDING").at(105.5, 171.4, "MELEDATHU HOUSE NEAR SCHOOL PALA").at(297.1, 171.4, "PALA, KOTTAYAM, KERALA").at(105.5, 178.5, "RAMAPURAM").at(297.1, 178.5, "686575")
            .at(105.5, 208.4, "KERALA").at(297.1, 208.4, "Telephone").at(380.0, 208.4, "(04822) 200000").at(21.4, 216.3, "Business/Occupation").at(105.5, 216.3, "Others").at(297.1, 216.3, "Mobile No.- ******8544").at(21.4, 243.3, "Period of Insurance").at(105.5, 243.3, "From 00:00 Hrs of 10/07/2026 To Midnight of 09/07/2027")
            .at(24.3, 296.1, "KL - 35 - A - 7404").at(21.4, 343.1, "Amount in words: Three thousand four hundred seventy-seven rupees only").at(292.2, 417.9, "Total (Rounded Off) :").at(420.0, 417.9, "3,477.00").at(292.2, 470.6, "AGENT PERSON , Mobile: 9400000001").page(),
        Sheet().at(20.7, 121.5, "Policy Number").at(105.0, 121.5, ":1000000000P100000000").at(20.7, 135.8, "Insured Name/ID").at(105.0, 135.8, ": MR SHAJI PAUL/23000000000").at(297.0, 135.8, "Insurance expiry Date & Time").at(430.0, 135.8, ":09/07/2027 midnight")
            .at(20.7, 144.7, "Insured address").at(105.0, 144.7, ":").at(297.0, 144.7, "Policy Issuing Office Address").at(430.0, 144.7, ":").at(21.4, 152.1, "MELEDATHU HOUSE NEAR SCHOOL PALA RAMAPURAM").at(297.0, 152.1, "SOME BUILDING PALA, KOTTAYAM, KERALA ,GST No.:-")
            .at(21.4, 159.3, "City:").at(60.0, 159.3, "KOTTAYAM").at(150.0, 159.3, "District: KOTTAYAM").at(21.4, 166.4, "State:").at(60.0, 166.4, "KERALA").at(150.0, 166.4, "Pincode: 686576").at(297.0, 166.4, "City:").at(21.4, 173.5, "Telephone:").at(150.0, 173.5, "Mobile:").at(200.0, 173.5, "******8544").at(297.0, 173.5, "State:").at(330.0, 173.5, "KERALA").at(420.0, 173.5, "Pincode:").at(480.0, 173.5, "686575")
            .at(21.4, 217.7, "Registration Number").at(120.0, 217.7, "KL - 35 - A - 7404").at(21.4, 232.7, "RTA Name").at(120.0, 232.7, "KL35 PALA").at(386.2, 487.7, "TOTAL PAYABLE PREMIUM").at(530.0, 491.3, "3,477.00").page(),
    )

    /** New India, private car. The name and the address stand in table cells next to their labels. */
    fun newIndia() = listOf(
        Sheet().at(43.2, 49.0, "THE NEW INDIA ASSURANCE CO. LTD.").at(197.6, 228.4, "Policy Number: 76000000000000000000").at(260.0, 352.4, "LEENA MATHEW .").at(109.4, 367.4, "To: PLATHOTTAM HOUSE MANJOOR, , ,MANJOOR ,KERALA, 686603").page(),
        Sheet().at(43.2, 53.0, "THE NEW INDIA ASSURANCE CO. LTD.").at(40.0, 178.8, "POLICY ISSUING OFFICE:").at(40.0, 210.8, "KERALA , 685584.").at(40.0, 273.0, "Insured Name").at(143.8, 273.0, "LEENA MATHEW .").at(351.4, 273.0, "Customer ID").at(456.4, 273.0, "PO20000000 (PAN No :NA)")
            .at(40.0, 286.0, "Insured Address").at(143.8, 286.0, "PLATHOTTAM HOUSE MANJOOR,,,").at(351.4, 286.0, "Contact Number").at(456.4, 286.0, "/ / XXXXXX7246").at(143.8, 295.0, "MANJOOR ,KERALA, 686603").at(351.4, 308.0, "Email")
            .at(38.0, 361.0, "Period of cover").at(143.8, 361.0, "29/08/2026 12:00:01 AM to 28/08/2027 11:59:59 PM").at(351.4, 361.0, "Receipt Number").at(38.0, 416.5, "Registration Number").at(143.8, 416.5, "KL-99-2662").at(351.4, 416.5, "Chassis no./Engine Number").page(),
        Sheet().at(38.0, 115.5, "Net Premium in Rs").at(300.0, 115.5, "4,872").at(38.0, 128.5, "GST in Rs").at(300.0, 128.5, "876").at(38.0, 141.5, "Total Payable in Rs").at(300.0, 141.5, "5,748").at(38.0, 154.5, "Total Payable in Rs(in words):").at(300.0, 154.5, "RUPEES FIVE THOUSAND SEVEN HUNDRED FORTY-EIGHT ONLY").page(),
    )

    /** Star Health: a letter to the customer and then the schedule. */
    fun starHealth() = listOf(
        Sheet().at(143.0, 38.8, "Star Health And Allied Insurance Company Limited").at(474.6, 95.0, "Date : 11-May-2026").at(48.0, 109.0, "To,").at(300.0, 109.0, "IMPORTANT").at(48.0, 127.0, "SUNIL JOSE ,").at(48.0, 138.0, "KALLARACKAL HOUSE").at(48.0, 148.9, "PARATHODE").at(48.0, 159.8, "MUNDAKAYAM, KOTTAYAM")
            .at(48.0, 172.2, "Kanjirappally Taluk,Kerala-686513").at(48.0, 182.9, "Mobile : 9999900020").at(48.0, 234.0, "Dear Customer,").at(48.0, 258.0, "Re: Health Insurance Policy - 3900000000000000").page(),
        Sheet().at(54.0, 157.0, "Customer Name : SUNIL JOSE").at(313.0, 157.0, "SAC Code").at(54.0, 208.0, "Proposer Name : SUNIL JOSE").at(313.0, 208.0, "Issuing Office Name").at(54.0, 222.0, "Proposer Address: KALLARACKAL HOUSE").at(313.0, 222.0, "Issuing Office Address : Second Floor")
            .at(134.0, 233.0, "PARATHODE").at(428.0, 233.0, "Business Centre").at(134.0, 243.9, "MUNDAKAYAM, KOTTAYAM").at(134.0, 254.8, "Kanjirappally Taluk Kerala 686513").at(428.0, 254.8, "Kakkanad, Ernakulam").at(428.0, 265.8, "Kochi Taluk Kerala 682030").at(55.0, 278.0, "Phone No").at(134.0, 278.0, ": 9999900020").at(313.0, 278.0, "Phone No").at(428.0, 278.0, ": 0484-3000000")
            .at(54.0, 410.6, "Base Product Premium: Rs. 17,611/-").at(54.0, 571.6, "Total Premium").at(134.0, 571.6, ": Rs. 18,370/-").at(54.0, 599.0, "Total Premium In Words : Rupees Eighteen thousand three hundred seventy").at(187.0, 610.0, "only")
            .at(54.0, 620.8, "Period of Insurance").at(134.0, 620.8, ": From : 13-May-2026 00:00").at(313.0, 620.8, "To : Midnight of 12-May-2027 Policy Term :1 Year").at(313.0, 522.5, "Phone No").at(428.0, 522.5, ":9400000001").page(),
    )
}
