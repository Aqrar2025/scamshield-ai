"""Brands often imitated in Malaysia: words to look for, and the addresses that really belong to them.

trust says what a link to the real address tells us about the message around it (see EASED in build_shared.py):
  sender  only the brand itself can publish there, so its own notices may talk about parcels, bills or accounts
  store   an official app store, so "install this app" is ordinary
  own     this project's own addresses
Places where anyone can post (WhatsApp, Telegram, Facebook, Google, Shopee...) have none: a real address there proves nothing.
"""
BRANDS = [
 dict(name="ScamShield AI", tokens=["scamshieldai"], domains=["scamshield-ai-seven-sable.vercel.app", "scamshield-download-drab.vercel.app"], trust="own"),
 dict(name="Google Play", tokens=["googleplaystore"], domains=["play.google.com"], trust="store"),
 dict(name="Apple App Store", tokens=["appleappstore"], domains=["apps.apple.com"], trust="store"),
 dict(name="Huawei AppGallery", tokens=["appgallery"], domains=["appgallery.huawei.com"], trust="store"),
 dict(name="Maybank", tokens=["maybank", "maybank2u", "m2u"], domains=["maybank.com", "maybank2u.com.my", "maybank.com.my"], trust="sender"),
 dict(name="CIMB", tokens=["cimb", "cimbclicks"], domains=["cimb.com", "cimb.com.my", "cimbclicks.com.my"], trust="sender"),
 dict(name="Public Bank", tokens=["publicbank", "pbebank"], domains=["publicbank.com.my", "pbebank.com", "publicbankgroup.com"], trust="sender"),
 dict(name="RHB", tokens=["rhbgroup", "rhbbank"], domains=["rhbgroup.com"], trust="sender"),
 dict(name="Hong Leong Bank", tokens=["hongleong", "hlb"], domains=["hlb.com.my", "hongleongconnect.my"], trust="sender"),
 dict(name="AmBank", tokens=["ambank", "ambankgroup"], domains=["ambank.com.my", "ambankgroup.com"], trust="sender"),
 dict(name="Bank Islam", tokens=["bankislam"], domains=["bankislam.com", "bankislam.com.my", "bankislam.biz"], trust="sender"),
 dict(name="BSN", tokens=["mybsn"], domains=["bsn.com.my", "mybsn.com.my"], trust="sender"),
 dict(name="Bank Rakyat", tokens=["bankrakyat", "irakyat"], domains=["bankrakyat.com.my", "irakyat.com.my"], trust="sender"),
 dict(name="Bank Negara Malaysia", tokens=["banknegara", "bnm"], domains=["bnm.gov.my"], trust="sender"),
 dict(name="Touch 'n Go", tokens=["touchngo", "tngdigital", "tngewallet"], domains=["touchngo.com.my", "tngdigital.com.my"], trust="sender"),
 dict(name="Pos Malaysia", tokens=["posmalaysia", "poslaju"], domains=["pos.com.my", "poslaju.com.my"], trust="sender"),
 dict(name="J&T Express", tokens=["jtexpress"], domains=["jtexpress.my", "jtexpress.com.my"], trust="sender"),
 dict(name="LHDN", tokens=["lhdn", "hasil", "mytax"], domains=["hasil.gov.my"], trust="sender"),
 dict(name="KWSP", tokens=["kwsp"], domains=["kwsp.gov.my"], trust="sender"),
 dict(name="PDRM", tokens=["pdrm", "semakmule"], domains=["rmp.gov.my"], trust="sender"),
 dict(name="MySejahtera", tokens=["mysejahtera"], domains=["mysejahtera.malaysia.gov.my", "malaysia.gov.my"], trust="sender"),
 dict(name="Tenaga Nasional", tokens=["tnb", "mytnb"], domains=["tnb.com.my", "mytnb.com.my"], trust="sender"),
 dict(name="Shopee", tokens=["shopee"], domains=["shopee.com.my", "shopee.com", "shopee.sg", "shp.ee"]),
 dict(name="Lazada", tokens=["lazada"], domains=["lazada.com.my", "lazada.com"]),
 dict(name="Grab", tokens=["grabpay"], domains=["grab.com"]),
 dict(name="WhatsApp", tokens=["whatsapp"], domains=["whatsapp.com", "wa.me"]),
 dict(name="Telegram", tokens=["telegram"], domains=["telegram.org", "t.me", "telegram.me"]),
 dict(name="Facebook", tokens=["facebook"], domains=["facebook.com", "fb.com"]),
 dict(name="Google", tokens=["google"], domains=["google.com", "google.com.my", "goo.gl"]),
 dict(name="Apple", tokens=["icloud", "appleid"], domains=["apple.com", "icloud.com"]),
 dict(name="Microsoft", tokens=["microsoft", "outlook365"], domains=["microsoft.com", "live.com", "office.com", "microsoftonline.com"]),
 dict(name="PayPal", tokens=["paypal"], domains=["paypal.com"]),
 dict(name="Netflix", tokens=["netflix"], domains=["netflix.com"]),
]
