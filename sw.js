// ========================================
// SJAM E-BUKU LOG
// GOOGLE CHROME SERVICE WORKER V6.0
// ========================================

'use strict';

// ========================================
// INSTALL SERVICE WORKER
// ========================================

self.addEventListener('install',event=>{

  event.waitUntil(

    self.skipWaiting()

  );

});

// ========================================
// AKTIFKAN SERVICE WORKER
// ========================================

self.addEventListener('activate',event=>{

  event.waitUntil(

    self.clients.claim()

  );

});

// ========================================
// APABILA NOTIFIKASI DITEKAN
// ========================================

self.addEventListener(

  'notificationclick',

  event=>{

    event.notification.close();

    const data=event.notification.data||{};

    event.waitUntil((async()=>{

      const target=new URL(

        './',

        self.registration.scope

      );

      const folder=target.pathname;

      const hasTrip=!!(

        data.tripId&&data.rev

      );

      if(data.page===folder+'index.html'){

        target.pathname=data.page;

      }

      const windows=await self.clients.matchAll({

        type:'window',

        includeUncontrolled:true

      });

      // CARI WEBSITE SJAM YANG SUDAH DIBUKA

      for(const client of windows){

        const url=new URL(client.url);

        if(url.origin!==target.origin){

          continue;

        }

        if(

          url.pathname!==folder&&

          url.pathname!==folder+'index.html'

        ){

          continue;

        }

        try{

          const focused=await client.focus();

          if(hasTrip){

            (focused||client).postMessage({

              type:'SJAM6',

              tripId:data.tripId,

              rev:data.rev

            });

          }

          return;

        }catch(error){

          console.warn(error);

        }

      }

      // BUKA WEBSITE SEMULA JIKA TAB
      // SUDAH DITUTUP

      if(hasTrip){

        target.hash=new URLSearchParams({

          sjamArrival:'1',

          tripId:data.tripId,

          rev:data.rev

        }).toString();

      }

      await self.clients.openWindow(

        target.href

      );

    })());

  }

);
