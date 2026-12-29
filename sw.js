// ========================================
// SJAM E-BUKU LOG
// SERVICE WORKER V5
// ========================================

'use strict';

// PASANG SERVICE WORKER

self.addEventListener('install',event=>{

  event.waitUntil(

    self.skipWaiting()

  );

});

// AKTIFKAN SERVICE WORKER

self.addEventListener('activate',event=>{

  event.waitUntil(

    self.clients.claim()

  );

});

// APABILA NOTIFIKASI DITEKAN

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

              type:'SJAM5',

              tripId:data.tripId,

              rev:data.rev

            });

          }

          return;

        }catch(error){

          console.warn(error);

        }

      }

      // BUKA WEBSITE JIKA TAB SUDAH DITUTUP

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
